package com.devtools.concmapview.test;

import com.devtools.concmapview.ConcurrentMapViewException;
import com.devtools.concmapview.ConcurrentMapViewService;
import com.devtools.concmapview.MapViewRequest;
import com.devtools.concmapview.MapViewResponse;
import com.devtools.concmapview.ViewStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

public class ConcurrentMapViewServiceCoreTest {
    private ConcurrentMapViewService service;

    @BeforeEach
    void setUp() {
        service = new ConcurrentMapViewService();
    }

    @Test
    void testReadOnlySafeViewStrategy() {
        MapViewRequest request = new MapViewRequest();
        request.setStrategy(ViewStrategy.READ_ONLY_SAFE_VIEW.name());
        Map<String, String> source = new HashMap<>();
        source.put("key1", "value1");
        source.put("key2", "value2");
        request.setSourceMap(source);

        MapViewResponse.ViewData result = service.exportView(request);

        assertEquals(ViewStrategy.READ_ONLY_SAFE_VIEW.name(), result.getStrategy());
        assertEquals(2, result.getTotalEntries());
        assertEquals("WEAK", result.getConsistencyLevel());
        assertNotNull(result.getFingerprint());
        assertFalse(result.getResultMap().isEmpty());
    }

    @Test
    void testLazyDefensiveCopyStrategy() {
        MapViewRequest request = new MapViewRequest();
        request.setStrategy(ViewStrategy.LAZY_DEFENSIVE_COPY.name());
        Map<String, String> source = new HashMap<>();
        source.put("key1", "value1");
        request.setSourceMap(source);

        MapViewResponse.ViewData result = service.exportView(request);

        assertEquals(ViewStrategy.LAZY_DEFENSIVE_COPY.name(), result.getStrategy());
        assertEquals("EVENTUAL", result.getConsistencyLevel());
    }

    @Test
    void testVersionedSnapshotStrategy() {
        MapViewRequest request = new MapViewRequest();
        request.setStrategy(ViewStrategy.VERSIONED_SNAPSHOT.name());
        Map<String, String> source = new HashMap<>();
        source.put("key1", "value1");
        request.setSourceMap(source);

        MapViewResponse.ViewData result = service.exportView(request);

        assertEquals(ViewStrategy.VERSIONED_SNAPSHOT.name(), result.getStrategy());
        assertEquals("STRONG", result.getConsistencyLevel());
        assertNotNull(result.getSnapshotVersion());
        assertTrue(result.getSnapshotVersion() > 0);
    }

    @Test
    void testInvalidStrategy() {
        MapViewRequest request = new MapViewRequest();
        request.setStrategy("INVALID_STRATEGY");
        request.setSourceMap(new HashMap<>());

        ConcurrentMapViewException exception = assertThrows(
                ConcurrentMapViewException.class,
                () -> service.exportView(request)
        );

        assertEquals("INVALID_STRATEGY", exception.getErrorCode());
    }

    @Test
    void testNullInput() {
        ConcurrentMapViewException exception = assertThrows(
                ConcurrentMapViewException.class,
                () -> service.exportView(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testEmptyStrategy() {
        MapViewRequest request = new MapViewRequest();
        request.setStrategy("");
        request.setSourceMap(new HashMap<>());

        ConcurrentMapViewException exception = assertThrows(
                ConcurrentMapViewException.class,
                () -> service.exportView(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testMasking() {
        MapViewRequest request = new MapViewRequest();
        request.setStrategy(ViewStrategy.READ_ONLY_SAFE_VIEW.name());
        Map<String, String> source = new HashMap<>();
        source.put("public", "publicValue");
        source.put("secret", "secretValue");
        request.setSourceMap(source);
        request.setMaskedFields(Arrays.asList("secret"));
        request.setMaskType("DEFAULT");

        MapViewResponse.ViewData result = service.exportView(request);

        assertEquals("***", result.getResultMap().get("secret"));
        assertEquals("publicValue", result.getResultMap().get("public"));
    }

    @Test
    void testPartialMasking() {
        MapViewRequest request = new MapViewRequest();
        request.setStrategy(ViewStrategy.READ_ONLY_SAFE_VIEW.name());
        Map<String, String> source = new HashMap<>();
        source.put("secret", "123456789");
        request.setSourceMap(source);
        request.setMaskedFields(Arrays.asList("secret"));
        request.setMaskType("PARTIAL");

        MapViewResponse.ViewData result = service.exportView(request);

        assertTrue(result.getResultMap().get("secret").startsWith("123"));
    }

    @Test
    void testMaxEntriesTruncation() {
        MapViewRequest request = new MapViewRequest();
        request.setStrategy(ViewStrategy.READ_ONLY_SAFE_VIEW.name());
        Map<String, String> source = new HashMap<>();
        for (int i = 0; i < 100; i++) {
            source.put("key" + i, "value" + i);
        }
        request.setSourceMap(source);
        request.setMaxEntries(50);

        MapViewResponse.ViewData result = service.exportView(request);

        assertEquals(100, result.getTotalEntries());
        assertTrue(result.getTruncatedEntries() > 0);
        assertTrue(result.getResultMap().size() <= 50);
    }

    @Test
    void testMaxValueBytesTruncation() {
        MapViewRequest request = new MapViewRequest();
        request.setStrategy(ViewStrategy.READ_ONLY_SAFE_VIEW.name());
        Map<String, String> source = new HashMap<>();
        source.put("small", "small");
        source.put("large", new String(new char[5000]).replace('\0', 'x'));
        request.setSourceMap(source);
        request.setMaxValueBytes(1000);

        MapViewResponse.ViewData result = service.exportView(request);

        assertTrue(result.getResultMap().containsKey("small"));
        assertFalse(result.getResultMap().containsKey("large"));
        assertTrue(result.getTruncatedEntries() > 0);
    }

    @Test
    void testEmptyMapFingerprint() {
        MapViewRequest request = new MapViewRequest();
        request.setStrategy(ViewStrategy.READ_ONLY_SAFE_VIEW.name());
        request.setSourceMap(new HashMap<>());

        MapViewResponse.ViewData result = service.exportView(request);

        assertEquals("0", result.getFingerprint());
        assertTrue(result.isEmpty());
    }

    @Test
    void testFingerprintStability() {
        Map<String, String> source = new HashMap<>();
        source.put("key1", "value1");
        source.put("key2", "value2");

        MapViewRequest request1 = new MapViewRequest();
        request1.setStrategy(ViewStrategy.VERSIONED_SNAPSHOT.name());
        request1.setSourceMap(source);

        MapViewRequest request2 = new MapViewRequest();
        request2.setStrategy(ViewStrategy.VERSIONED_SNAPSHOT.name());
        request2.setSourceMap(new HashMap<>(source));

        MapViewResponse.ViewData result1 = service.exportView(request1);
        MapViewResponse.ViewData result2 = service.exportView(request2);

        assertEquals(result1.getFingerprint(), result2.getFingerprint());
    }

    @Test
    void testSharedMapOperations() {
        service.updateSharedMap("testKey", "testValue");

        assertFalse(service.getSharedMap().isEmpty());
        assertEquals("testValue", service.getSharedMap().get("testKey"));

        service.clearSharedMap();
        assertTrue(service.getSharedMap().isEmpty());
    }

    @Test
    void testConcurrentReadWrite() throws InterruptedException, ExecutionException {
        ExecutorService executor = Executors.newFixedThreadPool(4);
        CountDownLatch latch = new CountDownLatch(1);

        service.updateSharedMap("initial", "value");

        Callable<MapViewResponse.ViewData> readerTask = () -> {
            latch.await();
            MapViewRequest request = new MapViewRequest();
            request.setStrategy(ViewStrategy.READ_ONLY_SAFE_VIEW.name());
            return service.exportView(request);
        };

        Callable<Void> writerTask = () -> {
            latch.await();
            for (int i = 0; i < 100; i++) {
                service.updateSharedMap("key" + i, "value" + i);
            }
            return null;
        };

        List<Future<MapViewResponse.ViewData>> readerFutures = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            readerFutures.add(executor.submit(readerTask));
        }

        Future<Void> writerFuture = executor.submit(writerTask);

        latch.countDown();

        writerFuture.get();
        for (Future<MapViewResponse.ViewData> future : readerFutures) {
            MapViewResponse.ViewData result = future.get();
            assertNotNull(result.getFingerprint());
        }

        executor.shutdown();
        executor.awaitTermination(5, TimeUnit.SECONDS);
    }
}
