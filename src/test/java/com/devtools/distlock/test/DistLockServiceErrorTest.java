package com.devtools.distlock.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.distlock.DistLockException;
import com.devtools.distlock.DistLockService;
import com.devtools.distlock.LockAcquireRequest;
import com.devtools.distlock.LockAcquireResult;
import com.devtools.distlock.LockReleaseRequest;
import com.devtools.distlock.LockRenewRequest;
import com.devtools.distlock.redis.StubRedisClient;

class DistLockServiceErrorTest {

    private DistLockService service;
    private StubRedisClient stubClient;

    @BeforeEach
    void setUp() {
        stubClient = new StubRedisClient();
        service = new DistLockService(stubClient);
    }

    @AfterEach
    void tearDown() {
        stubClient.clear();
    }

    @Test
    void testReleaseWithWrongToken() {
        LockAcquireRequest acquireRequest = new LockAcquireRequest("test-resource", 30);
        LockAcquireResult acquireResult = service.acquire(acquireRequest);
        assertTrue(acquireResult.acquired());

        LockReleaseRequest releaseRequest = new LockReleaseRequest(
                "test-resource",
                "wrong-token-1234567890123456789012345678"
        );

        DistLockException exception = assertThrows(
                DistLockException.class,
                () -> service.release(releaseRequest)
        );

        assertEquals("WRONG_TOKEN", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("令牌不匹配"));
    }

    @Test
    void testReleaseExpiredLock() {
        LockAcquireRequest acquireRequest = new LockAcquireRequest("test-resource", 30);
        LockAcquireResult acquireResult = service.acquire(acquireRequest);
        assertTrue(acquireResult.acquired());

        stubClient.expireKey("distlock:test-resource");

        LockReleaseRequest releaseRequest = new LockReleaseRequest(
                "test-resource",
                acquireResult.token()
        );

        DistLockException exception = assertThrows(
                DistLockException.class,
                () -> service.release(releaseRequest)
        );

        assertEquals("LOCK_NOT_EXIST", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("不存在或已过期"));
    }

    @Test
    void testRenewAfterExpire() {
        LockAcquireRequest acquireRequest = new LockAcquireRequest("test-resource", 30);
        LockAcquireResult acquireResult = service.acquire(acquireRequest);
        assertTrue(acquireResult.acquired());

        stubClient.expireKey("distlock:test-resource");

        LockRenewRequest renewRequest = new LockRenewRequest(
                "test-resource",
                acquireResult.token()
        );

        DistLockException exception = assertThrows(
                DistLockException.class,
                () -> service.renew(renewRequest)
        );

        assertEquals("LOCK_NOT_EXIST", exception.getErrorCode());
    }

    @Test
    void testRenewWithWrongToken() {
        LockAcquireRequest acquireRequest = new LockAcquireRequest("test-resource", 30);
        LockAcquireResult acquireResult = service.acquire(acquireRequest);
        assertTrue(acquireResult.acquired());

        LockRenewRequest renewRequest = new LockRenewRequest(
                "test-resource",
                "wrong-token-1234567890123456789012345678"
        );

        DistLockException exception = assertThrows(
                DistLockException.class,
                () -> service.renew(renewRequest)
        );

        assertEquals("WRONG_TOKEN", exception.getErrorCode());
    }

    @Test
    void testNullKeyAcquire() {
        LockAcquireRequest request = new LockAcquireRequest(null, 30);

        DistLockException exception = assertThrows(
                DistLockException.class,
                () -> service.acquire(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testEmptyTokenRelease() {
        LockReleaseRequest request = new LockReleaseRequest("test-resource", "   ");

        DistLockException exception = assertThrows(
                DistLockException.class,
                () -> service.release(request)
        );

        assertEquals("EMPTY_TOKEN", exception.getErrorCode());
    }

    @Test
    void testKeyTooLong() {
        StringBuilder longKey = new StringBuilder();
        for (int i = 0; i < 250; i++) {
            longKey.append('a');
        }

        LockAcquireRequest request = new LockAcquireRequest(longKey.toString(), 30);

        DistLockException exception = assertThrows(
                DistLockException.class,
                () -> service.acquire(request)
        );

        assertEquals("KEY_TOO_LONG", exception.getErrorCode());
    }

    @Test
    void testInvalidTtlTooSmall() {
        LockAcquireRequest request = new LockAcquireRequest("test-resource", 3);

        DistLockException exception = assertThrows(
                DistLockException.class,
                () -> service.acquire(request)
        );

        assertEquals("INVALID_TTL", exception.getErrorCode());
    }

    @Test
    void testInvalidTtlTooLarge() {
        LockAcquireRequest request = new LockAcquireRequest("test-resource", 500);

        DistLockException exception = assertThrows(
                DistLockException.class,
                () -> service.acquire(request)
        );

        assertEquals("INVALID_TTL", exception.getErrorCode());
    }
}
