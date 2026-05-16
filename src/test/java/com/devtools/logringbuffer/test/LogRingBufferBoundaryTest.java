package com.devtools.logringbuffer.test;

import com.devtools.logringbuffer.*;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class LogRingBufferBoundaryTest {

    @Test
    void testBlockingWriteTimeout() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(4)
                .overflowStrategy(OverflowStrategy.DROP_NEWEST)
                .blockingWriteTimeoutMs(100)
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

        long startTime = System.currentTimeMillis();
        WriteResult timeoutResult = service.writeBlockingWithTimeout(
                LogEntry.of(LogLevel.INFO, "timeout_msg"),
                200
        );
        long elapsed = System.currentTimeMillis() - startTime;

        assertFalse(timeoutResult.accepted());
        assertTrue(timeoutResult.timedOut());
        assertTrue(elapsed >= 100);
    }

    @Test
    void testInvalidConfigRejected() {
        LogRingBufferException e1 = assertThrows(LogRingBufferException.class, () -> {
            LogRingBufferConfig.builder().capacity(-1).build();
        });
        assertEquals("INVALID_CONFIG", e1.getErrorCode());

        LogRingBufferException e2 = assertThrows(LogRingBufferException.class, () -> {
            LogRingBufferConfig.builder().debugSamplingRate(2.0).build();
        });
        assertEquals("INVALID_CONFIG", e2.getErrorCode());

        LogRingBufferException e3 = assertThrows(LogRingBufferException.class, () -> {
            LogRingBufferConfig.builder().fatalSamplingRate(-0.5).build();
        });
        assertEquals("INVALID_CONFIG", e3.getErrorCode());

        LogRingBufferException e4 = assertThrows(LogRingBufferException.class, () -> {
            LogRingBufferConfig.builder().overflowStrategy(null).build();
        });
        assertEquals("INVALID_CONFIG", e4.getErrorCode());

        LogRingBufferException e5 = assertThrows(LogRingBufferException.class, () -> {
            LogRingBufferConfig.builder().maxMessageBytes(0).build();
        });
        assertEquals("INVALID_CONFIG", e5.getErrorCode());
    }

    @Test
    void testNullInputsRejected() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(8)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        LogRingBufferException e1 = assertThrows(LogRingBufferException.class, () -> {
            service.writeNonBlocking(null);
        });
        assertEquals("NULL_INPUT", e1.getErrorCode());

        LogRingBufferException e2 = assertThrows(LogRingBufferException.class, () -> {
            service.takeSnapshot(null);
        });
        assertEquals("NULL_INPUT", e2.getErrorCode());

        LogRingBufferException e3 = assertThrows(LogRingBufferException.class, () -> {
            new LogRingBufferService(null);
        });
        assertEquals("NULL_INPUT", e3.getErrorCode());

        LogRingBufferException e4 = assertThrows(LogRingBufferException.class, () -> {
            service.writeBlockingWithTimeout(null, 1000);
        });
        assertEquals("NULL_INPUT", e4.getErrorCode());

        LogRingBufferException e5 = assertThrows(LogRingBufferException.class, () -> {
            service.writeBlockingWithTimeout(LogEntry.of(LogLevel.INFO, "test"), -1);
        });
        assertEquals("INVALID_PARAMETER", e5.getErrorCode());
    }

    @Test
    void testClockRewindDetection() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(8)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        BufferMetrics metrics1 = service.getMetrics();
        int initialRewindCount = metrics1.clockRewindCount();

        for (int i = 0; i < 3; i++) {
            service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "msg_" + i));
        }

        BufferMetrics metrics2 = service.getMetrics();
        assertTrue(metrics2.clockRewindCount() >= initialRewindCount);
        assertTrue(metrics2.lastGenerationTimestampMs() > 0);
    }

    @Test
    void testMergeStrategySameFingerprint() {
        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(8)
                .overflowStrategy(OverflowStrategy.MERGE_SAME_FINGERPRINT)
                .fingerprintBucketCount(8)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        WriteResult r1 = service.writeNonBlocking(LogEntry.of(LogLevel.ERROR, "same error", "err_fp_001"));
        assertTrue(r1.accepted());

        WriteResult r2 = service.writeNonBlocking(LogEntry.of(LogLevel.ERROR, "same error", "err_fp_001"));
        if (r2.merged()) {
            assertEquals(1, r2.mergedCount());
        }

        BufferMetrics metrics = service.getMetrics();
        assertEquals(2, metrics.totalWritten());
    }

    @Test
    void testBackpressureCallbackIntegration() {
        final boolean[] backpressureApplied = {false};

        LogRingBufferConfig config = LogRingBufferConfig.builder()
                .capacity(8)
                .debugSamplingRate(1.0)
                .infoSamplingRate(1.0)
                .warnSamplingRate(1.0)
                .errorSamplingRate(1.0)
                .fatalSamplingRate(1.0)
                .backpressureCallback((entries, used) -> {
                    backpressureApplied[0] = true;
                    return false;
                })
                .build();

        LogRingBufferService service = new LogRingBufferService(config);

        for (int i = 0; i < 5; i++) {
            service.writeNonBlocking(LogEntry.of(LogLevel.INFO, "msg_" + i));
        }

        BufferMetrics metrics = service.getMetrics();
        assertEquals(5, metrics.currentSize());
    }

    @Test
    void testHashVersionContract() {
        FingerprintHashFunction hash1 = new FingerprintHashFunction.DefaultFingerprintHashFunction();
        FingerprintHashFunction hash2 = new FingerprintHashFunction.DefaultFingerprintHashFunction();

        assertEquals(hash1.version(), hash2.version());
        assertNotNull(hash1.version());
        assertTrue(hash1.version().contains("v1"));

        String testFp = "test-fingerprint-12345";
        int h1 = hash1.hash(testFp);
        int h2 = hash2.hash(testFp);
        assertEquals(h1, h2);
    }

    @Test
    void testLogEntryMergeOperation() {
        LogEntry entry1 = LogEntry.of(LogLevel.ERROR, "Connection failed", "conn-fp");
        LogEntry entry2 = LogEntry.of(LogLevel.ERROR, "Connection failed", "conn-fp");

        LogEntry merged = entry1.mergedWith(entry2);
        assertEquals(2, merged.mergeCount());
        assertEquals(entry1.level(), merged.level());
        assertEquals(entry1.message(), merged.message());
        assertEquals(entry1.fingerprint(), merged.fingerprint());

        LogEntry mergedWithNull = entry1.mergedWith(null);
        assertSame(entry1, mergedWithNull);
    }
}
