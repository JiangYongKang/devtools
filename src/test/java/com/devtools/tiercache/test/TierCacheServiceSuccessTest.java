package com.devtools.tiercache.test;

import com.devtools.tiercache.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class TierCacheServiceSuccessTest {

    private TierCacheService service;
    private AtomicLong mockTime;

    @BeforeEach
    void setUp() {
        mockTime = new AtomicLong(1000000L);
        service = new TierCacheService(mockTime::get);
    }

    @Test
    void testPutAndGetSuccess() {
        TierCacheConfig config = new TierCacheConfig(
                "test-ns",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(60000, 10))
        );
        service.createNamespace(config);

        TierCachePutResult putResult = service.put(new TierCachePutRequest("test-ns", "key1", "value1"));
        assertTrue(putResult.success());
        assertEquals(0, putResult.evictedEntries());

        TierCacheGetResult getResult = service.get(new TierCacheGetRequest("test-ns", "key1"));
        assertTrue(getResult.hit());
        assertEquals(0, getResult.hitLevel());
        assertEquals("value1", getResult.value());
    }

    @Test
    void testMultiLevelPromotion() {
        TierCacheConfig config = new TierCacheConfig(
                "multi-ns",
                CapacityPolicy.COUNT,
                List.of(
                        new TierLevelConfig(60000, 2),
                        new TierLevelConfig(300000, 5)
                )
        );
        service.createNamespace(config);

        service.put(new TierCachePutRequest("multi-ns", "A", "valA"));
        service.put(new TierCachePutRequest("multi-ns", "B", "valB"));

        TierCacheStats stats1 = service.getStats("multi-ns");
        assertEquals(2, stats1.totalEntries());

        service.put(new TierCachePutRequest("multi-ns", "C", "valC"));
        service.put(new TierCachePutRequest("multi-ns", "D", "valD"));

        TierCacheStats stats2 = service.getStats("multi-ns");
        assertEquals(4, stats2.totalEntries());
        assertEquals(2, stats2.evictionCount());

        TierCacheGetResult getC = service.get(new TierCacheGetRequest("multi-ns", "C"));
        assertTrue(getC.hit());
        assertEquals(0, getC.hitLevel());
    }

    @Test
    void testTtlExpirationWithMockClock() {
        TierCacheConfig config = new TierCacheConfig(
                "ttl-ns",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(1000, 10))
        );
        service.createNamespace(config);

        service.put(new TierCachePutRequest("ttl-ns", "expiring", "data"));
        TierCacheGetResult before = service.get(new TierCacheGetRequest("ttl-ns", "expiring"));
        assertTrue(before.hit());

        mockTime.set(2000000L);

        TierCacheGetResult after = service.get(new TierCacheGetRequest("ttl-ns", "expiring"));
        assertFalse(after.hit());
        assertNull(after.value());
    }

    @Test
    void testLruEvictionOrderCountPolicy() {
        TierCacheConfig config = new TierCacheConfig(
                "lru-ns",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(0, 3))
        );
        service.createNamespace(config);

        service.put(new TierCachePutRequest("lru-ns", "first", "v1"));
        service.put(new TierCachePutRequest("lru-ns", "second", "v2"));
        service.put(new TierCachePutRequest("lru-ns", "third", "v3"));

        TierCacheGetResult getFirst = service.get(new TierCacheGetRequest("lru-ns", "first"));
        assertTrue(getFirst.hit());

        TierCachePutResult putFourth = service.put(new TierCachePutRequest("lru-ns", "fourth", "v4"));
        assertEquals(1, putFourth.evictedEntries());

        TierCacheGetResult getSecond = service.get(new TierCacheGetRequest("lru-ns", "second"));
        assertFalse(getSecond.hit());

        TierCacheGetResult getFirstAgain = service.get(new TierCacheGetRequest("lru-ns", "first"));
        assertTrue(getFirstAgain.hit());

        TierCacheGetResult getThird = service.get(new TierCacheGetRequest("lru-ns", "third"));
        assertTrue(getThird.hit());

        TierCacheGetResult getFourth = service.get(new TierCacheGetRequest("lru-ns", "fourth"));
        assertTrue(getFourth.hit());
    }

    @Test
    void testStatsTracking() {
        TierCacheConfig config = new TierCacheConfig(
                "stats-ns",
                CapacityPolicy.COUNT,
                List.of(new TierLevelConfig(60000, 5))
        );
        service.createNamespace(config);

        service.put(new TierCachePutRequest("stats-ns", "k1", "v1"));
        service.put(new TierCachePutRequest("stats-ns", "k2", "v2"));

        service.get(new TierCacheGetRequest("stats-ns", "k1"));
        service.get(new TierCacheGetRequest("stats-ns", "k1"));
        service.get(new TierCacheGetRequest("stats-ns", "missing"));

        TierCacheStats stats = service.getStats("stats-ns");
        assertEquals("stats-ns", stats.namespace());
        assertEquals(1, stats.totalLevels());
        assertEquals(CapacityPolicy.COUNT, stats.capacityPolicy());
        assertEquals(2, stats.totalEntries());
        assertEquals(2, stats.hitCount());
        assertEquals(1, stats.missCount());
    }
}
