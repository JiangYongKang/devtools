package com.devtools.logringbuffer.test;

import com.devtools.logringbuffer.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class LogRingBufferServiceCoreTest {

    @Test
    void testWriteAndSnapshotBasic() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(8)
                .snapshotMaxEntries(100)
                .snapshotTimeBudgetMs(1000)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        for (int i = 0; i < 5; i++) {
            WriteResult result = service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "message_" + i));
            assertTrue(result.accepted());
        }

        BufferMetrics metrics = service.getMetrics();
        assertEquals(5, metrics.currentSize());
        assertEquals(5, metrics.totalWritten());
        assertEquals(5, metrics.totalAccepted());

        SnapshotResult snapshot = service.takeSnapshot(ConsistencyLevel.WEAK);
        assertEquals(ConsistencyLevel.WEAK, snapshot.consistencyLevel());
        assertFalse(snapshot.truncated());
        assertEquals(5, snapshot.entries().size());
    }

    @Test
    void testOverflowDropOldest() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(4)
                .overflowStrategy(OverflowStrategy.DROP_OLDEST)
                .snapshotMaxEntries(100)
                .snapshotTimeBudgetMs(1000)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        for (int i = 0; i < 3; i++) {
            WriteResult result = service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "msg_" + i));
            assertTrue(result.accepted());
            assertFalse(result.dropped());
            assertFalse(result.merged());
        }

        WriteResult overflowResult = service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "msg_overflow"));
        assertTrue(overflowResult.accepted());
        assertEquals(1, overflowResult.overwrittenCount());

        BufferMetrics metrics = service.getMetrics();
        assertEquals(1, metrics.totalOverwritten());
        assertEquals(3, metrics.currentSize());
    }

    @Test
    void testOverflowDropNewest() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(4)
                .overflowStrategy(OverflowStrategy.DROP_NEWEST)
                .snapshotMaxEntries(100)
                .snapshotTimeBudgetMs(1000)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        for (int i = 0; i < 3; i++) {
            WriteResult result = service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "msg_" + i));
            assertTrue(result.accepted());
        }

        WriteResult dropResult = service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "msg_dropped"));
        assertFalse(dropResult.accepted());
        assertTrue(dropResult.dropped());

        BufferMetrics metrics = service.getMetrics();
        assertEquals(1, metrics.totalDropped());
        assertEquals(3, metrics.currentSize());
    }

    @Test
    void testIllegalLogLineRejected() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(8)
                .maxMessageBytes(10)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        LogRingBufferException e = assertThrows(LogRingBufferException.class, () -> {
            service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "this message is way too long to fit"));
        });
        assertEquals("ILLEGAL_LOG_LINE", e.getErrorCode());
        assertNotNull(e.getMaxAllowed());
        assertEquals(10L, e.getMaxAllowed());

        LogRingBufferException emptyE = assertThrows(LogRingBufferException.class, () -> {
            LogEntry.of(LogLevel.INFO, "");
        });
        assertEquals("ILLEGAL_LOG_LINE", emptyE.getErrorCode());

        LogRingBufferException nullE = assertThrows(LogRingBufferException.class, () -> {
            LogEntry.of(null, "test");
        });
        assertEquals("NULL_INPUT", nullE.getErrorCode());
    }

    @Test
    void testSnapshotTruncation() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(16)
                .snapshotMaxEntries(5)
                .snapshotTimeBudgetMs(1000)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        for (int i = 0; i < 10; i++) {
            service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "msg_" + i));
        }

        SnapshotResult snapshot = service.takeSnapshot(ConsistencyLevel.WEAK);
        assertEquals(ConsistencyLevel.WEAK, snapshot.consistencyLevel());
        assertTrue(snapshot.truncated());
        assertEquals(5, snapshot.entries().size());
        assertTrue(snapshot.truncatedCount() > 0);
    }

    @Test
    void testMultiProducerMultiConsumer() throws Exception {
        int producerCount = 4;
        int messagesPerProducer = 100;
        int capacity = 64;

        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(capacity)
                .overflowStrategy(OverflowStrategy.DROP_OLDEST)
                .snapshotMaxEntries(1000)
                .snapshotTimeBudgetMs(5000)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);
        ExecutorService executor = Executors.newFixedThreadPool(producerCount);
        CyclicBarrier barrier = new CyclicBarrier(producerCount);
        CountDownLatch latch = new CountDownLatch(producerCount);
        AtomicLong writeResultsSum = new AtomicLong(0);

        for (int p = 0; p < producerCount; p++) {
            final int producerId = p;
            executor.submit(() -> {
                try {
                    barrier.await();
                    for (int m = 0; m < messagesPerProducer; m++) {
                        LogEntry entry = LogEntry.of(
                                LogLevel.INFO,
                                "producer_" + producerId + "_msg_" + m,
                                "fp_" + producerId
                        );
                        WriteResult result = service.writeNonBlocking(entry);
                        writeResultsSum.addAndGet(
                                result.acceptedCount() + 
                                result.droppedCount() + 
                                result.mergedCount()
                        );
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executor.shutdown();

        BufferMetrics metrics = service.getMetrics();
        assertTrue(metrics.totalWritten() > 0);
        assertTrue(metrics.totalAccepted() > 0);
        assertTrue(metrics.totalOverwritten() > 0);
        assertEquals(
            metrics.totalAccepted() + metrics.totalDropped() + metrics.totalOverwritten() + metrics.totalMerged(),
            metrics.totalWritten()
        );
    }

    @Test
    void testLevelBasedSampling() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(1024)
                .debugSamplingRate(0.0)
                .infoSamplingRate(0.0)
                .warnSamplingRate(0.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        for (int i = 0; i < 10; i++) {
            service.writeNonBlocking(LogEntry.of(LogLevel.DEBUG, "debug_" + i));
            service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "info_" + i));
            service.writeNonBlocking(LogEntry.of(LogLevel.WARN, "warn_" + i));
            service.writeNonBlocking(LogEntry.of(LogLevel.ERROR, "error_" + i));
            service.writeNonBlocking(LogEntry.of(LogLevel.FATAL, "fatal_" + i));
        }

        BufferMetrics metrics = service.getMetrics();
        assertEquals(50, metrics.totalWritten());
        assertEquals(20, metrics.totalAccepted());
        assertEquals(30, metrics.totalDropped());
    }

    @Test
    void testConsistencyLevels() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(8)
                .snapshotMaxEntries(100)
                .snapshotTimeBudgetMs(1000)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        for (int i = 0; i < 4; i++) {
            service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "msg_" + i));
        }

        SnapshotResult weakSnap = service.takeSnapshot(ConsistencyLevel.WEAK);
        assertEquals(ConsistencyLevel.WEAK, weakSnap.consistencyLevel());
        assertEquals(4, weakSnap.entries().size());

        SnapshotResult strongSnap = service.takeSnapshot(ConsistencyLevel.STRONG);
        assertEquals(ConsistencyLevel.STRONG, strongSnap.consistencyLevel());
        assertEquals(4, strongSnap.entries().size());
    }
}
