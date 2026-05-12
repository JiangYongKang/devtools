package com.devtools.rediscache.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.devtools.rediscache.RedisCacheBatchDeleteResult;
import com.devtools.rediscache.RedisCacheBatchDeleteRequest;
import com.devtools.rediscache.RedisCacheBatchGetResult;
import com.devtools.rediscache.RedisCacheBatchGetRequest;
import com.devtools.rediscache.RedisCacheBatchSetRequest;
import com.devtools.rediscache.RedisCacheBatchSetResult;
import com.devtools.rediscache.RedisCacheConfiguration;
import com.devtools.rediscache.RedisCacheDeleteResult;
import com.devtools.rediscache.RedisCacheDeleteRequest;
import com.devtools.rediscache.RedisCacheExistsResult;
import com.devtools.rediscache.RedisCacheExistsRequest;
import com.devtools.rediscache.RedisCacheGetResult;
import com.devtools.rediscache.RedisCacheGetRequest;
import com.devtools.rediscache.RedisCacheService;
import com.devtools.rediscache.RedisCacheSetResult;
import com.devtools.rediscache.RedisCacheSetRequest;

class RedisCacheServiceSuccessTest {

    @Test
    void testSetAndGet() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheSetRequest setRequest = RedisCacheSetRequest.of("test:key", "test-value", 60);
        RedisCacheSetResult setResult = service.set(setRequest);

        assertTrue(setResult.success());
        assertEquals("test:key", setResult.key());
        assertEquals(60, setResult.ttlSeconds());

        RedisCacheGetResult getResult = service.get(RedisCacheGetRequest.of("test:key"));

        assertTrue(getResult.exists());
        assertEquals("test-value", getResult.value());
        assertEquals("test:key", getResult.key());
    }

    @Test
    void testSetGetDelete() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheSetResult setResult = service.set(RedisCacheSetRequest.of("user:1001", "user-data", 300));
        assertTrue(setResult.success());

        RedisCacheGetResult getResult = service.get(RedisCacheGetRequest.of("user:1001"));
        assertEquals("user-data", getResult.value());

        RedisCacheExistsResult existsResult = service.exists(RedisCacheExistsRequest.of("user:1001"));
        assertTrue(existsResult.exists());

        RedisCacheDeleteResult deleteResult = service.delete(RedisCacheDeleteRequest.of("user:1001"));
        assertTrue(deleteResult.deleted());

        RedisCacheGetResult getAfterDelete = service.get(RedisCacheGetRequest.of("user:1001"));
        assertFalse(getAfterDelete.exists());
        assertNull(getAfterDelete.value());
    }

    @Test
    void testSetNx() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheSetResult firstSet = service.set(RedisCacheSetRequest.setNx("lock:resource", "owner1", 10));
        assertTrue(firstSet.success());

        RedisCacheSetResult secondSet = service.set(RedisCacheSetRequest.setNx("lock:resource", "owner2", 10));
        assertFalse(secondSet.success());

        RedisCacheGetResult getResult = service.get(RedisCacheGetRequest.of("lock:resource"));
        assertEquals("owner1", getResult.value());
    }

    @Test
    void testBatchSetAndGet() {
        RedisCacheService service = new RedisCacheService();

        List<RedisCacheBatchSetRequest.Entry> entries = Arrays.asList(
                new RedisCacheBatchSetRequest.Entry("batch:1", "value1"),
                new RedisCacheBatchSetRequest.Entry("batch:2", "value2"),
                new RedisCacheBatchSetRequest.Entry("batch:3", "value3")
        );

        RedisCacheBatchSetResult batchSetResult = service.batchSet(RedisCacheBatchSetRequest.of(entries, 120));
        assertTrue(batchSetResult.success());
        assertEquals(3, batchSetResult.keys().size());

        RedisCacheBatchGetResult batchGetResult = service.batchGet(
                RedisCacheBatchGetRequest.of(Arrays.asList("batch:1", "batch:2", "batch:3"))
        );

        Map<String, String> resultMap = batchGetResult.entries();
        assertEquals(3, resultMap.size());
        assertEquals("value1", resultMap.get("batch:1"));
        assertEquals("value2", resultMap.get("batch:2"));
        assertEquals("value3", resultMap.get("batch:3"));
    }

    @Test
    void testBatchDelete() {
        RedisCacheService service = new RedisCacheService();

        service.set(RedisCacheSetRequest.of("todelete:1", "data1"));
        service.set(RedisCacheSetRequest.of("todelete:2", "data2"));
        service.set(RedisCacheSetRequest.of("todelete:3", "data3"));

        RedisCacheBatchDeleteResult batchDeleteResult = service.batchDelete(
                RedisCacheBatchDeleteRequest.of(Arrays.asList("todelete:1", "todelete:2", "todelete:3"))
        );

        assertEquals(3, batchDeleteResult.deletedCount());
    }

    @Test
    void testBuildKey() {
        RedisCacheConfiguration config = RedisCacheConfiguration.defaultConfiguration()
                .withKeyPrefix("myapp:v1:");
        RedisCacheService service = new RedisCacheService(config);

        String fullKey = service.buildKey("user:profile:42");
        assertEquals("myapp:v1:user:profile:42", fullKey);

        String businessKey = service.parseBusinessKey(fullKey);
        assertEquals("user:profile:42", businessKey);
    }

    @Test
    void testDefaultTtl() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheSetResult result = service.set(RedisCacheSetRequest.of("default:ttl", "value"));
        assertEquals(RedisCacheConfiguration.DEFAULT_TTL_SECONDS, result.ttlSeconds());
    }

    @Test
    void testGetNotExists() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheGetResult result = service.get(RedisCacheGetRequest.of("nonexistent:key"));
        assertFalse(result.exists());
        assertNull(result.value());
    }
}
