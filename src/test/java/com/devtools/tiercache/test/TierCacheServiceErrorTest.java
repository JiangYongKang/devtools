package com.devtools.tiercache.test;

import com.devtools.tiercache.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class TierCacheServiceErrorTest {

    private TierCacheService service;

    @BeforeEach
    void setUp() {
        service = new TierCacheService();
    }

    @Test
    void testNullConfig() {
        TierCacheException e = assertThrows(TierCacheException.class, () -> service.createNamespace(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testInvalidNamespaceConfig() {
        TierCacheConfig config = new TierCacheConfig(
                "",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(60000, 10))
        );
        TierCacheException e = assertThrows(TierCacheException.class, () -> service.createNamespace(config));
        assertEquals("INVALID_NAMESPACE", e.getErrorCode());
    }

    @Test
    void testEmptyLevelsConfig() {
        TierCacheConfig config = new TierCacheConfig(
                "empty-ns",
                CapacityPolicy.COUNT,
                List.of()
        );
        TierCacheException e = assertThrows(TierCacheException.class, () -> service.createNamespace(config));
        assertEquals("INVALID_LEVELS", e.getErrorCode());
    }

    @Test
    void testTooManyLevelsConfig() {
        TierCacheConfig config = new TierCacheConfig(
                "toomany-ns",
                CapacityPolicy.COUNT,
                List.of(
                        new TierLevelConfig(60000, 1),
                        new TierLevelConfig(60000, 1),
                        new TierLevelConfig(60000, 1),
                        new TierLevelConfig(60000, 1),
                        new TierLevelConfig(60000, 1),
                        new TierLevelConfig(60000, 1)
                )
        );
        TierCacheException e = assertThrows(TierCacheException.class, () -> service.createNamespace(config));
        assertEquals("INVALID_LEVELS", e.getErrorCode());
    }

    @Test
    void testNegativeTtlConfig() {
        TierCacheConfig config = new TierCacheConfig(
                "negttl-ns",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(-1, 10))
        );
        TierCacheException e = assertThrows(TierCacheException.class, () -> service.createNamespace(config));
        assertEquals("INVALID_TTL", e.getErrorCode());
    }

    @Test
    void testZeroCapacityConfig() {
        TierCacheConfig config = new TierCacheConfig(
                "zerocap-ns",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(60000, 0))
        );
        TierCacheException e = assertThrows(TierCacheException.class, () -> service.createNamespace(config));
        assertEquals("INVALID_CAPACITY", e.getErrorCode());
    }

    @Test
    void testKeyTooLong() {
        TierCacheConfig config = new TierCacheConfig(
                "keyerr-ns",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(60000, 10))
        );
        service.createNamespace(config);

        String longKey = "a".repeat(300);

        TierCacheException e = assertThrows(TierCacheException.class,
                () -> service.put(new TierCachePutRequest("keyerr-ns", longKey, "value")));
        assertEquals("KEY_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testValueTooLarge() {
        TierCacheConfig config = new TierCacheConfig(
                "valerr-ns",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(60000, 10))
        );
        service.createNamespace(config);

        String longValue = "a".repeat(70000);

        TierCacheException e = assertThrows(TierCacheException.class,
                () -> service.put(new TierCachePutRequest("valerr-ns", "key", longValue)));
        assertEquals("VALUE_TOO_LARGE", e.getErrorCode());
    }

    @Test
    void testNamespaceNotFoundOnPut() {
        TierCacheException e = assertThrows(TierCacheException.class,
                () -> service.put(new TierCachePutRequest("nonexistent", "k", "v")));
        assertEquals("NAMESPACE_NOT_FOUND", e.getErrorCode());
    }

    @Test
    void testNamespaceNotFoundOnGet() {
        TierCacheException e = assertThrows(TierCacheException.class,
                () -> service.get(new TierCacheGetRequest("nonexistent", "k")));
        assertEquals("NAMESPACE_NOT_FOUND", e.getErrorCode());
    }

    @Test
    void testNullPutRequest() {
        TierCacheException e = assertThrows(TierCacheException.class, () -> service.put(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullGetRequest() {
        TierCacheException e = assertThrows(TierCacheException.class, () -> service.get(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullKeyOnPut() {
        TierCacheConfig config = new TierCacheConfig(
                "nullkey-ns",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(60000, 10))
        );
        service.createNamespace(config);

        TierCacheException e = assertThrows(TierCacheException.class,
                () -> service.put(new TierCachePutRequest("nullkey-ns", null, "v")));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullValueOnPut() {
        TierCacheConfig config = new TierCacheConfig(
                "nullval-ns",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(60000, 10))
        );
        service.createNamespace(config);

        TierCacheException e = assertThrows(TierCacheException.class,
                () -> service.put(new TierCachePutRequest("nullval-ns", "k", null)));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNamespaceNotFoundOnStats() {
        TierCacheException e = assertThrows(TierCacheException.class, () -> service.getStats("nonexistent"));
        assertEquals("NAMESPACE_NOT_FOUND", e.getErrorCode());
    }
}
