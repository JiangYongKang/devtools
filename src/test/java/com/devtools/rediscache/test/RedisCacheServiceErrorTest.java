package com.devtools.rediscache.test;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.rediscache.RedisCacheBatchDeleteRequest;
import com.devtools.rediscache.RedisCacheBatchGetRequest;
import com.devtools.rediscache.RedisCacheBatchSetRequest;
import com.devtools.rediscache.RedisCacheConfiguration;
import com.devtools.rediscache.RedisCacheException;
import com.devtools.rediscache.RedisCacheGetRequest;
import com.devtools.rediscache.RedisCacheService;
import com.devtools.rediscache.RedisCacheSetRequest;

class RedisCacheServiceErrorTest {

    @Test
    void testNullKey() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.set(new RedisCacheSetRequest(null, "value", null, null));
        });

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertEquals("key", exception.getComponent());
    }

    @Test
    void testNullValue() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.set(new RedisCacheSetRequest("valid:key", null, null, null));
        });

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertEquals("value", exception.getComponent());
    }

    @Test
    void testEmptyKey() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.set(RedisCacheSetRequest.of("", "value"));
        });

        assertEquals("INVALID_KEY", exception.getErrorCode());
    }

    @Test
    void testKeyWithSpace() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.set(RedisCacheSetRequest.of("invalid key", "value"));
        });

        assertEquals("INVALID_KEY", exception.getErrorCode());
    }

    @Test
    void testKeyWithControlCharacter() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.set(RedisCacheSetRequest.of("invalid\nkey", "value"));
        });

        assertEquals("INVALID_KEY", exception.getErrorCode());
    }

    @Test
    void testKeyTooLong() {
        RedisCacheService service = new RedisCacheService();
        int maxLen = RedisCacheConfiguration.DEFAULT_MAX_KEY_LENGTH;
        StringBuilder sb = new StringBuilder(maxLen + 1);
        for (int i = 0; i < maxLen + 1; i++) {
            sb.append('a');
        }

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.set(RedisCacheSetRequest.of(sb.toString(), "value"));
        });

        assertEquals("KEY_TOO_LONG", exception.getErrorCode());
    }

    @Test
    void testValueTooLarge() {
        RedisCacheService service = new RedisCacheService();
        int maxSize = RedisCacheConfiguration.DEFAULT_MAX_VALUE_SIZE;
        StringBuilder sb = new StringBuilder(maxSize + 1);
        for (int i = 0; i < maxSize + 1; i++) {
            sb.append('a');
        }

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.set(RedisCacheSetRequest.of("test:key", sb.toString()));
        });

        assertEquals("VALUE_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testNegativeTtl() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.set(RedisCacheSetRequest.of("test:key", "value", -1L));
        });

        assertEquals("INVALID_TTL", exception.getErrorCode());
    }

    @Test
    void testBatchTooLarge() {
        RedisCacheService service = new RedisCacheService();
        int maxBatch = RedisCacheConfiguration.DEFAULT_MAX_BATCH_SIZE;

        List<RedisCacheBatchSetRequest.Entry> entries = new ArrayList<>(maxBatch + 1);
        for (int i = 0; i < maxBatch + 1; i++) {
            entries.add(new RedisCacheBatchSetRequest.Entry("key:" + i, "value" + i));
        }

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.batchSet(RedisCacheBatchSetRequest.of(entries));
        });

        assertEquals("BATCH_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testEmptyBatchSet() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.batchSet(RedisCacheBatchSetRequest.of(new ArrayList<>()));
        });

        assertEquals("EMPTY_BATCH", exception.getErrorCode());
    }

    @Test
    void testEmptyBatchGet() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.batchGet(RedisCacheBatchGetRequest.of(new ArrayList<>()));
        });

        assertEquals("EMPTY_BATCH", exception.getErrorCode());
    }

    @Test
    void testEmptyBatchDelete() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.batchDelete(RedisCacheBatchDeleteRequest.of(new ArrayList<>()));
        });

        assertEquals("EMPTY_BATCH", exception.getErrorCode());
    }

    @Test
    void testNullConfiguration() {
        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            new RedisCacheService(null);
        });

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testGetWithInvalidKey() {
        RedisCacheService service = new RedisCacheService();

        RedisCacheException exception = assertThrows(RedisCacheException.class, () -> {
            service.get(RedisCacheGetRequest.of("key with spaces"));
        });

        assertEquals("INVALID_KEY", exception.getErrorCode());
    }
}
