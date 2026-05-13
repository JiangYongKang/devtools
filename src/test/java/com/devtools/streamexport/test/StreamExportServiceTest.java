package com.devtools.streamexport.test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.Iterator;

import org.junit.jupiter.api.Test;

import com.devtools.streamexport.StreamExportException;
import com.devtools.streamexport.StreamExportRequest;
import com.devtools.streamexport.StreamExportResult;
import com.devtools.streamexport.StreamExportService;

class StreamExportServiceTest {

    private final StreamExportService service = new StreamExportService();

    @Test
    void testFullExportSuccess() {
        List<String> columns = Arrays.asList("name", "age", "city");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("Alice", "30", "New York"));
        rows.add(Arrays.asList("Bob", "25", "Los Angeles"));
        rows.add(Arrays.asList("Charlie", "35", "Chicago"));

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
        Supplier<Iterator<List<String>>> rowsSupplier = rows::iterator;

        StreamExportResult result = service.export(request, rowsSupplier, baos, cancelled);

        assertEquals("COMPLETED", result.status());
        assertEquals(3L, result.totalRows());
        assertEquals(3L, result.writtenRows());
        assertTrue(result.writtenBytes() > 0);
        assertFalse(result.hadReplacement());

        String output = baos.toString(StandardCharsets.UTF_8);
        String[] lines = output.split("\n", -1);
        assertEquals("name,age,city", lines[0]);
        assertEquals("Alice,30,New York", lines[1]);
        assertEquals("Bob,25,Los Angeles", lines[2]);
        assertEquals("Charlie,35,Chicago", lines[3]);
        assertEquals("", lines[4]);
    }

    @Test
    void testExportWithQuoting() {
        List<String> columns = Arrays.asList("text", "number");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("Hello, world", "100"));
        rows.add(Arrays.asList("Quote \"inside\"", "200"));
        rows.add(Arrays.asList("Line\nbreak", "300"));

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                false,
                1000L,
                30000L,
                1000,
                8192,
                columns
        );

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);
        Supplier<Iterator<List<String>>> rowsSupplier = rows::iterator;

        StreamExportResult result = service.export(request, rowsSupplier, baos, cancelled);

        assertEquals("COMPLETED", result.status());
        assertEquals(3L, result.totalRows());

        String output = baos.toString(StandardCharsets.UTF_8);
        String[] lines = output.split("\n", -1);
        assertEquals("\"Hello, world\",100", lines[0]);
        assertEquals("\"Quote \"\"inside\"\"\",200", lines[1]);
        assertTrue(lines[2].startsWith("\"Line"));
    }

    static class BlockingAfterFirstWriteOutputStream extends OutputStream {
        private final ByteArrayOutputStream delegate = new ByteArrayOutputStream();
        private final CountDownLatch firstWriteLatch = new CountDownLatch(1);
        private final CountDownLatch canContinueLatch = new CountDownLatch(1);
        private volatile boolean blockAfterFirstWrite = true;

        public CountDownLatch getFirstWriteLatch() {
            return firstWriteLatch;
        }

        public void unblock() {
            canContinueLatch.countDown();
        }

        @Override
        public void write(int b) throws IOException {
            if (firstWriteLatch.getCount() > 0) {
                firstWriteLatch.countDown();
                delegate.write(b);
                return;
            }
            if (blockAfterFirstWrite) {
                try {
                    canContinueLatch.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted");
                }
            }
            delegate.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            if (firstWriteLatch.getCount() > 0) {
                firstWriteLatch.countDown();
                delegate.write(b, off, len);
                return;
            }
            if (blockAfterFirstWrite) {
                try {
                    canContinueLatch.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted");
                }
            }
            delegate.write(b, off, len);
        }

        @Override
        public void flush() throws IOException {
            delegate.flush();
        }

        public byte[] toByteArray() {
            return delegate.toByteArray();
        }
    }

    @Test
    void testCancellationStopsExport() {
        List<String> columns = Arrays.asList("id", "value");
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            rows.add(Arrays.asList(String.valueOf(i), "value-" + i));
        }

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1L,
                30000L,
                1000,
                8192,
                columns
        );

        AtomicBoolean cancelled = new AtomicBoolean(false);
        BlockingAfterFirstWriteOutputStream outputStream = new BlockingAfterFirstWriteOutputStream();

        CountDownLatch doneLatch = new CountDownLatch(1);
        final StreamExportException[] exceptionHolder = new StreamExportException[1];

        Thread exporterThread = new Thread(() -> {
            try {
                service.export(request, rows::iterator, outputStream, cancelled);
            } catch (StreamExportException e) {
                exceptionHolder[0] = e;
            } finally {
                doneLatch.countDown();
            }
        });

        Thread cancellerThread = new Thread(() -> {
            try {
                outputStream.getFirstWriteLatch().await();
                Thread.sleep(20);
                cancelled.set(true);
                Thread.sleep(50);
                outputStream.unblock();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        exporterThread.start();
        cancellerThread.start();

        try {
            doneLatch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        assertNotNull(exceptionHolder[0], "Expected cancellation exception, but export completed successfully");
        assertEquals(StreamExportService.getErrorCodeCancelled(), exceptionHolder[0].getErrorCode());
        assertTrue(outputStream.toByteArray().length > 0, "Should have written some data before cancellation");
    }

    @Test
    void testWriteFailurePropagates() {
        List<String> columns = Arrays.asList("id", "value");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("1", "test"));

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1L,
                30000L,
                1000,
                8192,
                columns
        );

        AtomicBoolean cancelled = new AtomicBoolean(false);

        OutputStream failingStream = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("Disk full");
            }

            @Override
            public void write(byte[] b) throws IOException {
                throw new IOException("Disk full");
            }

            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                throw new IOException("Disk full");
            }
        };

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(request, rows::iterator, failingStream, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeWriteFailure(), exception.getErrorCode());
    }

    @Test
    void testInvalidColumnName() {
        List<String> columns = Arrays.asList("valid", "");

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

        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("a", "b"));

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(request, rows::iterator, baos, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeInvalidColumn(), exception.getErrorCode());
    }

    @Test
    void testRowWidthExceeded() {
        List<String> columns = Arrays.asList("id", "data");

        StringBuilder hugeValue = new StringBuilder();
        for (int i = 0; i < 10000; i++) {
            hugeValue.append('x');
        }

        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("1", hugeValue.toString()));

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1000L,
                30000L,
                1000,
                1000,
                columns
        );

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(request, rows::iterator, baos, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeRowWidthExceeded(), exception.getErrorCode());
    }

    @Test
    void testSurrogatePairReplacementMarked() {
        List<String> columns = Arrays.asList("text");

        String badSurrogate = "test" + '\uD800' + "end";

        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList(badSurrogate));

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

        StreamExportResult result = service.export(request, rows::iterator, baos, cancelled);

        assertEquals("COMPLETED", result.status());
        assertTrue(result.hadReplacement());
    }

    @Test
    void testColumnCountExceeded() {
        List<String> columns = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            columns.add("col-" + i);
        }

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1000L,
                30000L,
                50,
                8192,
                columns
        );

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        List<List<String>> rows = new ArrayList<>();

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(request, rows::iterator, baos, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeColumnCountExceeded(), exception.getErrorCode());
    }

    @Test
    void testColumnMismatch() {
        List<String> columns = Arrays.asList("a", "b", "c");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("1", "2", "3"));
        rows.add(Arrays.asList("1", "2"));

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

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(request, rows::iterator, baos, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeColumnMismatch(), exception.getErrorCode());
    }

    @Test
    void testInvalidCharset() {
        List<String> columns = Arrays.asList("a");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("1"));

        StreamExportRequest request = new StreamExportRequest(
                "INVALID-CHARSET-12345",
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

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(request, rows::iterator, baos, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeInvalidCharset(), exception.getErrorCode());
    }

    static class SlowOutputStream extends OutputStream {
        private final ByteArrayOutputStream delegate = new ByteArrayOutputStream();
        private final long delayMs;

        public SlowOutputStream(long delayMs) {
            this.delayMs = delayMs;
        }

        @Override
        public void write(int b) throws IOException {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted");
            }
            delegate.write(b);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted");
            }
            delegate.write(b, off, len);
        }

        @Override
        public void flush() throws IOException {
            delegate.flush();
        }

        public byte[] toByteArray() {
            return delegate.toByteArray();
        }
    }

    @Test
    void testWriteTimeout() {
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
                100L,
                1000,
                8192,
                columns
        );

        SlowOutputStream slowStream = new SlowOutputStream(50);
        AtomicBoolean cancelled = new AtomicBoolean(false);

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(request, rows::iterator, slowStream, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeWriteTimeout(), exception.getErrorCode());
        assertTrue(slowStream.toByteArray().length > 0, "Should have written some data before timeout");
    }

    @Test
    void testNullRequest() {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        List<List<String>> rows = new ArrayList<>();

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(null, rows::iterator, baos, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeNullInput(), exception.getErrorCode());
    }

    @Test
    void testEmptyColumns() {
        List<String> columns = new ArrayList<>();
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
        List<List<String>> rows = new ArrayList<>();

        StreamExportException exception = assertThrows(StreamExportException.class, () -> {
            service.export(request, rows::iterator, baos, cancelled);
        });

        assertEquals(StreamExportService.getErrorCodeEmptyColumns(), exception.getErrorCode());
    }

    @Test
    void testSameInputProducesSameOutput() {
        List<String> columns = Arrays.asList("name", "age");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("Alice", "30"));
        rows.add(Arrays.asList("Bob", "25"));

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

        ByteArrayOutputStream baos1 = new ByteArrayOutputStream();
        ByteArrayOutputStream baos2 = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        List<List<String>> rows2 = new ArrayList<>(rows);

        service.export(request, rows::iterator, baos1, cancelled);
        service.export(request, rows2::iterator, baos2, cancelled);

        assertArrayEquals(baos1.toByteArray(), baos2.toByteArray());
    }

    @Test
    void testNullCellValues() {
        List<String> columns = Arrays.asList("a", "b", "c");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("1", null, "3"));

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                false,
                1000L,
                30000L,
                1000,
                8192,
                columns
        );

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        StreamExportResult result = service.export(request, rows::iterator, baos, cancelled);

        assertEquals("COMPLETED", result.status());
        String output = baos.toString(StandardCharsets.UTF_8);
        assertEquals("1,,3\n", output);
    }

    @Test
    void testCustomDelimiter() {
        List<String> columns = Arrays.asList("a", "b");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("1", "2"));

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                "\t",
                "\"",
                false,
                1000L,
                30000L,
                1000,
                8192,
                columns
        );

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        service.export(request, rows::iterator, baos, cancelled);

        String output = baos.toString(StandardCharsets.UTF_8);
        assertEquals("1\t2\n", output);
    }

    @Test
    void testNoQuoteEscape() {
        List<String> columns = Arrays.asList("text");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("Hello, \"world\""));

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\n",
                ",",
                "",
                false,
                1000L,
                30000L,
                1000,
                8192,
                columns
        );

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        service.export(request, rows::iterator, baos, cancelled);

        String output = baos.toString(StandardCharsets.UTF_8);
        assertEquals("Hello, \"world\"\n", output);
    }

    @Test
    void testCrlfLineSeparator() {
        List<String> columns = Arrays.asList("a");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("1"));
        rows.add(Arrays.asList("2"));

        StreamExportRequest request = new StreamExportRequest(
                "UTF-8",
                "\r\n",
                ",",
                "\"",
                false,
                1000L,
                30000L,
                1000,
                8192,
                columns
        );

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        AtomicBoolean cancelled = new AtomicBoolean(false);

        service.export(request, rows::iterator, baos, cancelled);

        byte[] bytes = baos.toByteArray();
        assertEquals('1', bytes[0]);
        assertEquals('\r', bytes[1]);
        assertEquals('\n', bytes[2]);
        assertEquals('2', bytes[3]);
        assertEquals('\r', bytes[4]);
        assertEquals('\n', bytes[5]);
    }
}
