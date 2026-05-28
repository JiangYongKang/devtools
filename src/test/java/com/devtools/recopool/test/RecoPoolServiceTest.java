package com.devtools.recopool.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.recopool.RecoPoolApiRequest;
import com.devtools.recopool.RecoPoolException;
import com.devtools.recopool.RecoPoolLimits;
import com.devtools.recopool.RecoPoolService;

/**
 * 推荐池曝光计数核心服务单测。
 * 覆盖：首次曝光、超上限 witness、去重冲突、键非法、缓存失效、并发竞态、批量部分失败。
 * 不使用 @DisplayName；单测间通过 reset() 隔离状态。
 */
class RecoPoolServiceTest {

    private RecoPoolService service;
    private static final String POOL_ID = "test-pool";
    private static final String DEDUP_KEY = "content-001";
    private static final String USER_PLACEHOLDER = "user-group-A";
    private static final String RULE_VERSION = RecoPoolLimits.RULE_VERSION;

    @BeforeEach
    void setUp() {
        service = new RecoPoolService();
    }

    @AfterEach
    void tearDown() {
        service.reset();
    }

    /** 中文说明：首次曝光——canExpose=true，currentExposure=1，dedupWitness.isDuplicate=false。 */
    @Test
    void testFirstExposure() {
        RecoPoolService.ExposureResult r = service.checkAndCount(
                POOL_ID, DEDUP_KEY, USER_PLACEHOLDER, RULE_VERSION, true);
        assertTrue(r.canExpose());
        assertEquals(1, r.currentExposure());
        assertEquals(RecoPoolLimits.MAX_EXPOSURE_PER_WINDOW - 1, r.remainingQuota());
        assertNotNull(r.dedupWitness());
        assertFalse(r.dedupWitness().isDuplicate());
        assertEquals("HIGH", r.credibility());
        assertTrue(r.success());
    }

    /** 中文说明：去重标记——第二次相同键曝光，canExpose=true（仍允许），但 dedupWitness.isDuplicate=true。 */
    @Test
    void testDedupMarkedButAllowed() {
        service.checkAndCount(POOL_ID, DEDUP_KEY, USER_PLACEHOLDER, RULE_VERSION, true);
        RecoPoolService.ExposureResult r = service.checkAndCount(
                POOL_ID, DEDUP_KEY, USER_PLACEHOLDER, RULE_VERSION, true);
        assertTrue(r.canExpose());
        assertEquals(2, r.currentExposure());
        assertNotNull(r.dedupWitness());
        assertTrue(r.dedupWitness().isDuplicate());
        assertEquals(DEDUP_KEY, r.dedupWitness().duplicateKey());
        assertEquals("HIGH", r.credibility());
    }

    /** 中文说明：超上限 witness——同一键连续曝光达上限后阻断，含 limitWitness，canExpose=false。 */
    @Test
    void testExposureLimitExceeded() {
        String key = "limit-test-key";
        RecoPoolService.ExposureResult r = null;
        for (int i = 0; i < RecoPoolLimits.MAX_EXPOSURE_PER_WINDOW + 1; i++) {
            r = service.checkAndCount(POOL_ID, key, USER_PLACEHOLDER, RULE_VERSION, true);
        }
        assertNotNull(r);
        assertFalse(r.canExpose());
        assertNotNull(r.limitWitness());
        assertTrue(r.limitWitness().isLimitExceeded());
        assertEquals(RecoPoolLimits.MAX_EXPOSURE_PER_WINDOW, r.limitWitness().currentCount());
        assertEquals(RecoPoolLimits.MAX_EXPOSURE_PER_WINDOW, r.limitWitness().maxLimit());
        assertNotNull(r.dedupWitness());
        assertTrue(r.dedupWitness().isDuplicate());
    }

    /** 中文说明：键非法——去重键超过最大字节数，抛 INVALID_DEDUP_KEY。 */
    @Test
    void testInvalidDedupKey() {
        StringBuilder longKey = new StringBuilder();
        for (int i = 0; i < RecoPoolLimits.MAX_DEDUP_KEY_BYTES + 1; i++) {
            longKey.append("a");
        }
        RecoPoolException ex = assertThrows(RecoPoolException.class, () ->
                service.checkAndCount(POOL_ID, longKey.toString(), USER_PLACEHOLDER, RULE_VERSION, true));
        assertEquals(RecoPoolException.ErrorCode.INVALID_DEDUP_KEY, ex.getErrorCode());
    }

    /** 中文说明：规则版本冲突——版本不匹配，抛 VERSION_MISMATCH。 */
    @Test
    void testVersionMismatch() {
        RecoPoolException ex = assertThrows(RecoPoolException.class, () ->
                service.checkAndCount(POOL_ID, DEDUP_KEY, USER_PLACEHOLDER, "wrong-version", true));
        assertEquals(RecoPoolException.ErrorCode.VERSION_MISMATCH, ex.getErrorCode());
    }

    /** 中文说明：Redis 模拟失败——返回 credibility=LOW，canExpose=true（降级允许）。 */
    @Test
    void testRedisSimulatedFailure() {
        service.setSimulateRedisFailure(true);
        RecoPoolService.ExposureResult r = service.checkAndCount(
                POOL_ID, DEDUP_KEY, USER_PLACEHOLDER, RULE_VERSION, true);
        assertTrue(r.canExpose());
        assertEquals("LOW", r.credibility());
        assertTrue(r.success());
    }

    /** 中文说明：仅预检不计数——incrementExposure=false，currentExposure 保持 0。 */
    @Test
    void testPreflightOnlyNoIncrement() {
        RecoPoolService.ExposureResult r1 = service.checkAndCount(
                POOL_ID, DEDUP_KEY, USER_PLACEHOLDER, RULE_VERSION, false);
        assertTrue(r1.canExpose());
        assertEquals(0, r1.currentExposure());
        RecoPoolService.ExposureResult r2 = service.checkAndCount(
                POOL_ID, DEDUP_KEY, USER_PLACEHOLDER, RULE_VERSION, true);
        assertTrue(r2.canExpose());
        assertEquals(1, r2.currentExposure());
    }

    /** 中文说明：批量部分失败——混合成功与失败项，partialFailures 含对应 index。 */
    @Test
    void testBatchPartialFailure() {
        List<RecoPoolApiRequest> items = new ArrayList<>();
        items.add(new RecoPoolApiRequest(POOL_ID, "key-ok", USER_PLACEHOLDER, RULE_VERSION, true));
        items.add(new RecoPoolApiRequest(POOL_ID, "", USER_PLACEHOLDER, RULE_VERSION, true));
        items.add(new RecoPoolApiRequest(POOL_ID, "key-ok2", USER_PLACEHOLDER, RULE_VERSION, true));
        RecoPoolService.BatchResult br = service.checkAndCountBatch(items);
        assertEquals(3, br.results().size());
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertNotNull(br.results().get(2));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
        assertFalse(br.success());
    }

    /** 中文说明：批量大小超限——超过 MAX_BATCH_ITEMS，抛 SIZE_REJECTED。 */
    @Test
    void testBatchSizeRejected() {
        List<RecoPoolApiRequest> items = new ArrayList<>();
        for (int i = 0; i < RecoPoolLimits.MAX_BATCH_ITEMS + 1; i++) {
            items.add(new RecoPoolApiRequest(POOL_ID, "k" + i, USER_PLACEHOLDER, RULE_VERSION, true));
        }
        RecoPoolException ex = assertThrows(RecoPoolException.class, () ->
                service.checkAndCountBatch(items));
        assertEquals(RecoPoolException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    /** 中文说明：并发竞态——同一去重键多线程并发曝光，最终计数正确，达上限前全部成功。 */
    @Test
    void testConcurrentExposureSameKey() throws InterruptedException {
        int threadCount = 10;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        ExecutorService exec = Executors.newFixedThreadPool(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger blockedCount = new AtomicInteger(0);
        String concurrentKey = "concurrent-key";
        for (int i = 0; i < threadCount; i++) {
            exec.submit(() -> {
                try {
                    startLatch.await();
                    RecoPoolService.ExposureResult r = service.checkAndCount(
                            POOL_ID, concurrentKey, USER_PLACEHOLDER, RULE_VERSION, true);
                    if (r.canExpose()) {
                        successCount.incrementAndGet();
                    } else {
                        blockedCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        startLatch.countDown();
        doneLatch.await(10, TimeUnit.SECONDS);
        exec.shutdown();
        assertEquals(threadCount, successCount.get());
        assertEquals(0, blockedCount.get());
        RecoPoolService.ExposureResult finalResult = service.checkAndCount(
                POOL_ID, concurrentKey, USER_PLACEHOLDER, RULE_VERSION, false);
        assertEquals(threadCount, finalResult.currentExposure());
    }

    /** 中文说明：不同去重键可并发——多键多线程曝光，全部成功。 */
    @Test
    void testConcurrentExposureDifferentKeys() throws InterruptedException {
        int threadCount = 20;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        ExecutorService exec = Executors.newFixedThreadPool(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        for (int i = 0; i < threadCount; i++) {
            String key = "diff-key-" + i;
            exec.submit(() -> {
                try {
                    startLatch.await();
                    RecoPoolService.ExposureResult r = service.checkAndCount(
                            POOL_ID, key, USER_PLACEHOLDER, RULE_VERSION, true);
                    if (r.canExpose()) {
                        successCount.incrementAndGet();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    doneLatch.countDown();
                }
            });
        }
        startLatch.countDown();
        doneLatch.await(10, TimeUnit.SECONDS);
        exec.shutdown();
        assertEquals(threadCount, successCount.get());
    }
}
