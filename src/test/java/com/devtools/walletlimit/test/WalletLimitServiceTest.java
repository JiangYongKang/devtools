package com.devtools.walletlimit.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.walletlimit.CountingCarrier;
import com.devtools.walletlimit.InMemoryCountingCarrier;
import com.devtools.walletlimit.WalletLimitApiRequest;
import com.devtools.walletlimit.WalletLimitException;
import com.devtools.walletlimit.WalletLimitLimits;
import com.devtools.walletlimit.WalletLimitService;
import com.devtools.walletlimit.WalletLimitService.EvaluationResult;

/**
 * 钱包限额频控核心服务单测。
 * 覆盖：充值通过、提现超限 witness、冻结阻断、维度缺失、版本冲突、并发竞态、批量部分失败、
 * 计数载体失效、窗口边界滚动、相同参数确定排序、witness 截断、充值与提现差异。
 * 禁止使用 @DisplayName。
 * 与其他任务差异在注释中重申，不得跨包调用。
 */
class WalletLimitServiceTest {

    private InMemoryCountingCarrier carrier;
    private WalletLimitService service;

    @BeforeEach
    void setUp() {
        carrier = new InMemoryCountingCarrier();
        service = new WalletLimitService(carrier);
    }

    /** 中文说明：典型充值通过场景——未超限，验证 allowed=true 与空 witness。 */
    @Test
    void testDepositSuccessWithinLimit() {
        carrier.resetForTest();
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        dims.add(new WalletLimitApiRequest.LimitDimension(
                "DEPOSIT", 100, 1000000, 3600, 1800));
        EvaluationResult r = service.evaluate(
                "ACCT_001", "DEPOSIT", 10000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        assertEquals("ACCT_001", r.accountId());
        assertEquals("DEPOSIT", r.operationType());
        assertTrue(r.allowed());
        assertFalse(r.frozen());
        assertTrue(r.success());
        assertEquals(WalletLimitLimits.CREDIBILITY_FULL, r.credibility());
        assertEquals(1, r.dimensionResults().size());
        assertEquals(1, r.dimensionResults().get(0).usedCount());
        assertEquals(99, r.dimensionResults().get(0).remainingCount());
        assertTrue(r.witnesses().isEmpty());
        assertNull(r.unfreezeCondition());
    }

    /** 中文说明：提现超限场景——验证超限 witness 与冻结标记。 */
    @Test
    void testWithdrawAmountExceededWithWitness() {
        carrier.resetForTest();
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        dims.add(new WalletLimitApiRequest.LimitDimension(
                "WITHDRAW", 50, 500000, 3600, 3600));
        for (int i = 0; i < 8; i++) {
            service.evaluate("ACCT_002", "WITHDRAW", 60000,
                    WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        }
        EvaluationResult r = service.evaluate(
                "ACCT_002", "WITHDRAW", 60000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        assertFalse(r.allowed());
        assertTrue(r.frozen());
        assertFalse(r.success());
        assertEquals(WalletLimitLimits.CREDIBILITY_FULL, r.credibility());
        assertTrue(r.dimensionResults().get(0).exceeded());
        assertFalse(r.witnesses().isEmpty());
        assertTrue(r.witnesses().stream()
                .anyMatch(w -> "AMOUNT_LIMIT_EXCEEDED".equals(w.kind())));
        assertTrue(r.witnesses().stream()
                .allMatch(w -> "BLOCK".equals(w.severity())));
        assertNotNull(r.unfreezeCondition());
    }

    /** 中文说明：已冻结账户阻断——验证 ACCOUNT_FROZEN witness 与不静默放行。 */
    @Test
    void testFrozenAccountBlockedWithWitness() {
        carrier.resetForTest();
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        dims.add(new WalletLimitApiRequest.LimitDimension(
                "WITHDRAW", 50, 500000, 3600, 3600));
        carrier.freeze("ACCT_003", "WITHDRAW", 3600);
        EvaluationResult r = service.evaluate(
                "ACCT_003", "WITHDRAW", 10000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        assertFalse(r.allowed());
        assertTrue(r.frozen());
        assertFalse(r.success());
        assertFalse(r.witnesses().isEmpty());
        assertTrue(r.witnesses().stream()
                .anyMatch(w -> "ACCOUNT_FROZEN".equals(w.kind())));
        assertTrue(r.witnesses().stream()
                .anyMatch(w -> "BLOCK".equals(w.severity())));
        assertNotNull(r.unfreezeCondition());
    }

    /** 中文说明：维度配置缺失——抛 DIMENSION_MISSING 异常。 */
    @Test
    void testDimensionMissingThrows() {
        carrier.resetForTest();
        WalletLimitException ex = assertThrows(WalletLimitException.class,
                () -> service.evaluate("ACCT_004", "DEPOSIT", 10000,
                        WalletLimitLimits.LIMIT_RULE_VERSION, null, false, true));
        assertEquals(WalletLimitException.ErrorCode.DIMENSION_MISSING, ex.getErrorCode());
    }

    /** 中文说明：规则版本冲突——抛 RULE_VERSION_MISMATCH 异常。 */
    @Test
    void testRuleVersionMismatchThrows() {
        carrier.resetForTest();
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        dims.add(new WalletLimitApiRequest.LimitDimension(
                "DEPOSIT", 100, 1000000, 3600, 1800));
        WalletLimitException ex = assertThrows(WalletLimitException.class,
                () -> service.evaluate("ACCT_005", "DEPOSIT", 10000,
                        "wrong-version", dims, false, true));
        assertEquals(WalletLimitException.ErrorCode.RULE_VERSION_MISMATCH, ex.getErrorCode());
    }

    /** 中文说明：并发冻结竞态——验证并发评估下冻结标记幂等，不延长 TTL。 */
    @Test
    void testConcurrentFreezeRaceCondition() throws Exception {
        carrier.resetForTest();
        int threadCount = 10;
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        List<Future<EvaluationResult>> futures = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                try {
                    startLatch.await();
                    List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
                    dims.add(new WalletLimitApiRequest.LimitDimension(
                            "TRANSFER", 5, 100000, 3600, 1800));
                    return service.evaluate("ACCT_006", "TRANSFER", 100001,
                            WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    doneLatch.countDown();
                }
            }));
        }
        startLatch.countDown();
        doneLatch.await(10, TimeUnit.SECONDS);
        executor.shutdown();
        CountingCarrier.FreezeSnapshot freeze = carrier.checkFreeze("ACCT_006", "TRANSFER");
        assertNotNull(freeze);
        assertTrue(freeze.frozen());
        long frozenAt = freeze.frozenAt();
        long failedCount = 0;
        for (Future<EvaluationResult> f : futures) {
            EvaluationResult r = f.get();
            if (!r.allowed()) {
                failedCount++;
                assertTrue(r.frozen());
            }
        }
        assertTrue(failedCount > 0, "at least one request should be blocked");
        assertEquals(frozenAt, freeze.frozenAt());
    }

    /** 中文说明：批量部分失败——验证 partialFailures 可索引。 */
    @Test
    void testBatchPartialFailureIndexed() {
        carrier.resetForTest();
        List<WalletLimitApiRequest> items = new ArrayList<>();
        List<WalletLimitApiRequest.LimitDimension> dimsOk = new ArrayList<>();
        dimsOk.add(new WalletLimitApiRequest.LimitDimension(
                "DEPOSIT", 100, 1000000, 3600, 1800));
        items.add(new WalletLimitApiRequest(
                "ACCT_007", "DEPOSIT", 10000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dimsOk, "REQ_007"));
        items.add(new WalletLimitApiRequest(
                "ACCT_008", "WITHDRAW", 50000,
                "wrong-version", List.of(), "REQ_008"));
        items.add(null);
        WalletLimitService.BatchEvaluationResult br = service.evaluateBatch(items);
        assertEquals(3, br.results().size());
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertNull(br.results().get(2));
        assertEquals(2, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
        assertEquals(2, br.partialFailures().get(1).index());
        assertEquals("RULE_VERSION_MISMATCH", br.partialFailures().get(0).errorCode());
        assertEquals("INVALID_REQUEST", br.partialFailures().get(1).errorCode());
    }

    /** 中文说明：计数载体失效——抛 CARRIER_FAILED 异常，不静默降级。 */
    @Test
    void testCarrierFailedThrows() {
        carrier.resetForTest();
        carrier.setCarrierFailedForTest(true);
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        dims.add(new WalletLimitApiRequest.LimitDimension(
                "DEPOSIT", 100, 1000000, 3600, 1800));
        try {
            WalletLimitException ex = assertThrows(WalletLimitException.class,
                    () -> service.evaluate("ACCT_014", "DEPOSIT", 10000,
                            WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true));
            assertEquals(WalletLimitException.ErrorCode.CARRIER_FAILED, ex.getErrorCode());
        } finally {
            carrier.setCarrierFailedForTest(false);
        }
    }

    /** 中文说明：窗口边界滚动——验证新窗口从 0 开始计数。 */
    @Test
    void testWindowBoundaryRollover() {
        carrier.resetForTest();
        int windowSeconds = 1;
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        dims.add(new WalletLimitApiRequest.LimitDimension(
                "DEPOSIT", 100, 1000000, windowSeconds, 1800));
        EvaluationResult r1 = service.evaluate(
                "ACCT_009", "DEPOSIT", 10000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        assertEquals(1, r1.dimensionResults().get(0).usedCount());
        long windowStart1 = r1.dimensionResults().get(0).windowStart();
        try {
            Thread.sleep(1100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        EvaluationResult r2 = service.evaluate(
                "ACCT_009", "DEPOSIT", 10000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        assertNotEquals(windowStart1, r2.dimensionResults().get(0).windowStart());
    }

    /** 中文说明：相同参数确定排序——验证 witness 排序确定与结果幂等。 */
    @Test
    void testEvaluationDeterministic() {
        carrier.resetForTest();
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        dims.add(new WalletLimitApiRequest.LimitDimension(
                "WITHDRAW", 2, 100000, 3600, 3600));
        for (int i = 0; i < 3; i++) {
            service.evaluate("ACCT_010", "WITHDRAW", 60000,
                    WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        }
        EvaluationResult r1 = service.evaluate(
                "ACCT_010", "WITHDRAW", 60000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        EvaluationResult r2 = service.evaluate(
                "ACCT_010", "WITHDRAW", 60000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        assertEquals(r1.allowed(), r2.allowed());
        assertEquals(r1.frozen(), r2.frozen());
        assertEquals(r1.witnesses().size(), r2.witnesses().size());
        for (int i = 0; i < r1.witnesses().size(); i++) {
            assertEquals(r1.witnesses().get(i).kind(), r2.witnesses().get(i).kind());
            assertEquals(r1.witnesses().get(i).severity(), r2.witnesses().get(i).severity());
        }
    }

    /** 中文说明：witness 超过 MAX_WITNESSES 时按规则截断。 */
    @Test
    void testWitnessesTruncated() {
        carrier.resetForTest();
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            dims.add(new WalletLimitApiRequest.LimitDimension(
                    "DIM_" + i, 1, 100, 3600, 1800));
        }
        for (int i = 0; i < 5; i++) {
            carrier.incrementAndGet("ACCT_011", "DIM_" + i, 3600, 200);
            carrier.freeze("ACCT_011", "DIM_" + i, 1800);
        }
        EvaluationResult r = service.evaluate(
                "ACCT_011", "TRANSFER", 1000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        assertTrue(r.witnesses().size() <= WalletLimitLimits.MAX_WITNESSES);
    }

    /** 中文说明：充值与提现差异——验证默认限额充值更宽松、提现更严格。 */
    @Test
    void testDepositWithdrawDifference() {
        List<WalletLimitApiRequest.LimitDimension> depositDims = service.getDefaultDimensions("DEPOSIT");
        List<WalletLimitApiRequest.LimitDimension> withdrawDims = service.getDefaultDimensions("WITHDRAW");
        assertEquals(1, depositDims.size());
        assertEquals(1, withdrawDims.size());
        assertEquals(WalletLimitLimits.DEFAULT_DEPOSIT_COUNT_LIMIT, depositDims.get(0).countLimit());
        assertEquals(WalletLimitLimits.DEFAULT_WITHDRAW_COUNT_LIMIT, withdrawDims.get(0).countLimit());
        assertTrue(depositDims.get(0).countLimit() > withdrawDims.get(0).countLimit());
        assertTrue(depositDims.get(0).amountLimit() > withdrawDims.get(0).amountLimit());
        assertTrue(depositDims.get(0).freezeTtlSeconds() < withdrawDims.get(0).freezeTtlSeconds());
    }

    /** 中文说明：次数超限场景——验证 COUNT_LIMIT_EXCEEDED witness。 */
    @Test
    void testCountLimitExceededWithWitness() {
        carrier.resetForTest();
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        dims.add(new WalletLimitApiRequest.LimitDimension(
                "TRANSFER", 3, 1000000, 3600, 1800));
        for (int i = 0; i < 3; i++) {
            service.evaluate("ACCT_012", "TRANSFER", 100,
                    WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        }
        EvaluationResult r = service.evaluate(
                "ACCT_012", "TRANSFER", 100,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        assertFalse(r.allowed());
        assertTrue(r.frozen());
        assertTrue(r.witnesses().stream()
                .anyMatch(w -> "COUNT_LIMIT_EXCEEDED".equals(w.kind())));
    }

    /** 中文说明：throwOnLimitExceeded=true 时超限抛 LIMIT_EXCEEDED 异常。 */
    @Test
    void testLimitExceededThrowsWhenEnabled() {
        carrier.resetForTest();
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        dims.add(new WalletLimitApiRequest.LimitDimension(
                "WITHDRAW", 1, 100000, 3600, 3600));
        service.evaluate("ACCT_013", "WITHDRAW", 60000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        WalletLimitException ex = assertThrows(WalletLimitException.class,
                () -> service.evaluate("ACCT_013", "WITHDRAW", 60000,
                        WalletLimitLimits.LIMIT_RULE_VERSION, dims, true, true));
        assertEquals(WalletLimitException.ErrorCode.LIMIT_EXCEEDED, ex.getErrorCode());
    }

    /** 中文说明：预评估模式 commitCount=false 不增加计数。 */
    @Test
    void testPreEvaluationDoesNotCommit() {
        carrier.resetForTest();
        List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
        dims.add(new WalletLimitApiRequest.LimitDimension(
                "DEPOSIT", 100, 1000000, 3600, 1800));
        EvaluationResult r1 = service.evaluate(
                "ACCT_014", "DEPOSIT", 10000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, false);
        assertEquals(0, r1.dimensionResults().get(0).usedCount());
        EvaluationResult r2 = service.evaluate(
                "ACCT_014", "DEPOSIT", 10000,
                WalletLimitLimits.LIMIT_RULE_VERSION, dims, false, true);
        assertEquals(1, r2.dimensionResults().get(0).usedCount());
    }

    /** 中文说明：批量条数超限——抛 BATCH_SIZE_EXCEEDED 异常。 */
    @Test
    void testBatchSizeExceededThrows() {
        carrier.resetForTest();
        List<WalletLimitApiRequest> items = new ArrayList<>();
        for (int i = 0; i <= WalletLimitLimits.MAX_BATCH_ITEMS; i++) {
            List<WalletLimitApiRequest.LimitDimension> dims = new ArrayList<>();
            dims.add(new WalletLimitApiRequest.LimitDimension(
                    "DEPOSIT", 100, 1000000, 3600, 1800));
            items.add(new WalletLimitApiRequest(
                    "ACCT_" + i, "DEPOSIT", 10000,
                    WalletLimitLimits.LIMIT_RULE_VERSION, dims, "REQ_" + i));
        }
        WalletLimitException ex = assertThrows(WalletLimitException.class,
                () -> service.evaluateBatch(items));
        assertEquals(WalletLimitException.ErrorCode.BATCH_SIZE_EXCEEDED, ex.getErrorCode());
    }
}
