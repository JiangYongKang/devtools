package com.devtools.streamexport.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;

import com.devtools.streamexport.StreamExportException;
import com.devtools.streamexport.StreamExportRequest;
import com.devtools.streamexport.StreamExportResult;
import com.devtools.streamexport.StreamExportService;

class StreamExportBackpressureTest {

    private final StreamExportService service = new StreamExportService();

    static class BlockingOutputStream extends OutputStream {
        private final BlockingQueue<Byte> queue;
        private final ByteArrayOutputStream captured = new ByteArrayOutputStream();
        private volatile boolean closed = false;
        private volatile long blockedMs = 0;

        public BlockingOutputStream(int capacity) {
            this.queue = new ArrayBlockingQueue<>(capacity);
        }

        @Override
        public void write(int b) throws IOException {
            try {
                long start = System.currentTimeMillis();
                boolean offered = queue.offer((byte) b, 1, TimeUnit.SECONDS);
                long end = System.currentTimeMillis();
                blockedMs += (end - start);
                if (!offered) {
                    throw new IOException("Backpressure: queue full, timeout waiting");
                }
                captured.write(b);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while waiting for backpressure");
            }
        }

        @Override
        public void write(byte[] b) throws IOException {
            write(b, 0, b.length);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            for (int i = 0; i < len; i++) {
                write(b[off + i]);
            }
        }

        @Override
        public void flush() throws IOException {
        }

        @Override
        public void close() throws IOException {
            closed = true;
        }

        public byte[] getCapturedBytes() {
            return captured.toByteArray();
        }

        public long getBlockedMs() {
            return blockedMs;
        }

        public int availableCapacity() {
            return queue.remainingCapacity();
        }

        public void drain() {
            List<Byte> drained = new ArrayList<>();
            queue.drainTo(drained);
        }
    }

    @Test
    void testBackpressureWithBlockingOutputStream() {
        List<String> columns = Arrays.asList("id", "value");
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            rows.add(Arrays.asList(String.valueOf(i), "value-" + i));
        }

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1L,
                5000L,
                1000,
                8192,
                columns
        );

        BlockingOutputStream blockingStream = new BlockingOutputStream(10);
        AtomicBoolean cancelled = new AtomicBoolean(false);

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(request, () -> rows.iterator(), blockingStream, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeWriteFailure(), exception.getErrorCode());
        assertTrue(blockingStream.getBlockedMs() > 0);
        assertTrue(blockingStream.getCapturedBytes().length > 0);
    }

    @Test
    void testPartialWriteCapturedBeforeBackpressureFailure() {
        List<String> columns = Arrays.asList("id");
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            rows.add(Arrays.asList(String.valueOf(i)));
        }

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1L,
                5000L,
                1000,
                8192,
                columns
        );

        BlockingOutputStream blockingStream = new BlockingOutputStream(5);
        AtomicBoolean cancelled = new AtomicBoolean(false);

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(request, () -> rows.iterator(), blockingStream, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeWriteFailure(), exception.getErrorCode());

        byte[] written = blockingStream.getCapturedBytes();
        assertTrue(written.length > 0);
        assertTrue(written.length < 500);
    }

    @Test
    void testFlushIntervalControlsBuffering() {
        List<String> columns = Arrays.asList("id");
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            rows.add(Arrays.asList(String.valueOf(i)));
        }

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                10L,
                30000L,
                1000,
                8192,
                columns
        );

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        StreamExportResult result = service.export(request, () -> rows.iterator(), baos, cancelled);

        assertEquals("COMPLETED", result.status());
        assertEquals(100L, result.totalRows());
        assertEquals(100L, result.writtenRows());
        assertTrue(baos.size() > 0);
    }

    @Test
    void testWrittenBytesAccounting() {
        List<String> columns = Arrays.asList("a", "b");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("1", "2"));
        rows.add(Arrays.asList("3", "4"));

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1000L,
                30000L,
                1000,
                8192,
                columns
        );

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        StreamExportResult result = service.export(request, () -> rows.iterator(), baos, cancelled);

        assertEquals("COMPLETED", result.status());
        assertEquals(baos.size(), result.writtenBytes().intValue());
    }
}
