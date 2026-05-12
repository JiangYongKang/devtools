package com.devtools.distlock.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.distlock.DistLockService;
import com.devtools.distlock.LockAcquireRequest;
import com.devtools.distlock.LockAcquireResult;
import com.devtools.distlock.LockReleaseRequest;
import com.devtools.distlock.LockReleaseResult;
import com.devtools.distlock.LockRenewRequest;
import com.devtools.distlock.LockRenewResult;
import com.devtools.distlock.redis.StubRedisClient;

class DistLockServiceSuccessTest {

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
    void testAcquireLockSuccess() {
        LockAcquireRequest request = new LockAcquireRequest("test-resource", 30);
        LockAcquireResult result = service.acquire(request);

        assertTrue(result.acquired());
        assertEquals("test-resource", result.key());
        assertNotNull(result.token());
        assertEquals(32, result.token().length());
        assertEquals(30, result.ttlSeconds());
        assertEquals(0, result.renewCount());
        assertEquals(30L, result.remainingTtlSeconds());
    }

    @Test
    void testReleaseLockSuccess() {
        LockAcquireRequest acquireRequest = new LockAcquireRequest("test-resource", 30);
        LockAcquireResult acquireResult = service.acquire(acquireRequest);
        assertTrue(acquireResult.acquired());

        LockReleaseRequest releaseRequest = new LockReleaseRequest(
                "test-resource",
                acquireResult.token()
        );
        LockReleaseResult releaseResult = service.release(releaseRequest);

        assertTrue(releaseResult.released());
        assertEquals("test-resource", releaseResult.key());
    }

    @Test
    void testRenewLockSuccess() {
        LockAcquireRequest acquireRequest = new LockAcquireRequest("test-resource", 30);
        LockAcquireResult acquireResult = service.acquire(acquireRequest);
        assertTrue(acquireResult.acquired());

        LockRenewRequest renewRequest = new LockRenewRequest(
                "test-resource",
                acquireResult.token()
        );
        LockRenewResult renewResult = service.renew(renewRequest);

        assertTrue(renewResult.renewed());
        assertEquals("test-resource", renewResult.key());
        assertEquals(acquireResult.token(), renewResult.token());
        assertEquals(1, renewResult.renewCount());
    }

    @Test
    void testAcquireReleaseRenewCompleteFlow() {
        String key = "order:12345";

        LockAcquireResult acquire = service.acquire(new LockAcquireRequest(key, 60));
        assertTrue(acquire.acquired());
        assertNotNull(acquire.token());

        LockRenewResult renew1 = service.renew(new LockRenewRequest(key, acquire.token()));
        assertTrue(renew1.renewed());
        assertEquals(1, renew1.renewCount());

        LockRenewResult renew2 = service.renew(new LockRenewRequest(key, acquire.token()));
        assertTrue(renew2.renewed());
        assertEquals(2, renew2.renewCount());

        LockReleaseResult release = service.release(new LockReleaseRequest(key, acquire.token()));
        assertTrue(release.released());
    }

    @Test
    void testDefaultTtlUsed() {
        LockAcquireRequest request = new LockAcquireRequest("test-resource", null);
        LockAcquireResult result = service.acquire(request);

        assertTrue(result.acquired());
        assertEquals(30, result.ttlSeconds());
    }
}
