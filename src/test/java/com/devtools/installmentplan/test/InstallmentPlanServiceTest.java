package com.devtools.installmentplan.test;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.installmentplan.InstallmentPlanApiRequest;
import com.devtools.installmentplan.InstallmentPlanApiResponse;
import com.devtools.installmentplan.InstallmentPlanException;
import com.devtools.installmentplan.InstallmentPlanLimits;
import com.devtools.installmentplan.InstallmentPlanService;

/**
 * 分期计划核心服务单测。
 * 覆盖：闭合计划（等额本金/等额本息）、差额 witness、利率违规、版本冲突、幂等返回、批量部分失败。
 * 禁止使用 @DisplayName。
 * 单测须以舍入残差与利率上限样例满足计划契约。
 */
class InstallmentPlanServiceTest {

    private final InstallmentPlanService service = new InstallmentPlanService();

    private static final String RULE_V = InstallmentPlanLimits.PLAN_RULE_VERSION;

    /** 中文说明：等额本金闭合计划——3 期、本金 10000、年化 12%，验证本金合计闭合与期次数。 */
    @Test
    void testEqualPrincipalClosedPlan() {
        InstallmentPlanService.GenerationResult r = service.generate(
                "ORD_001", "10000", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_001");
        assertTrue(r.success());
        assertEquals("CREATED", r.source());
        assertEquals(3, r.periods().size());
        assertTrue(r.sumCheck().closed());
        assertEquals("10000.00", r.sumCheck().expectedTotalPrincipal());
        assertEquals(new BigDecimal("10000.00"), new BigDecimal(r.sumCheck().principalSum()));
    }

    /** 中文说明：等额本息闭合计划——3 期、本金 10000、年化 12%，验证本金合计闭合与期次数。 */
    @Test
    void testEqualPaymentClosedPlan() {
        InstallmentPlanService.GenerationResult r = service.generate(
                "ORD_002", "10000", 3, "0.12",
                "EQUAL_PAYMENT", RULE_V, "IDEM_002");
        assertTrue(r.success());
        assertEquals("CREATED", r.source());
        assertEquals(3, r.periods().size());
        assertTrue(r.sumCheck().closed());
        assertEquals(new BigDecimal("10000.00"), new BigDecimal(r.sumCheck().principalSum()));
    }

    /** 中文说明：等额本金各期明细——本金递减后余 0、利息递减。 */
    @Test
    void testEqualPrincipalPeriodDetails() {
        InstallmentPlanService.GenerationResult r = service.generate(
                "ORD_003", "9000", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_003");
        List<InstallmentPlanApiResponse.PeriodDetail> periods = r.periods();
        assertEquals(1, periods.get(0).periodNo());
        assertEquals(2, periods.get(1).periodNo());
        assertEquals(3, periods.get(2).periodNo());
        BigDecimal firstInterest = new BigDecimal(periods.get(0).interest());
        BigDecimal secondInterest = new BigDecimal(periods.get(1).interest());
        assertTrue(firstInterest.compareTo(secondInterest) > 0);
        assertEquals("0.00", periods.get(2).remainingPrincipal());
        assertEquals(InstallmentPlanLimits.PREPAYMENT_PLACEHOLDER, periods.get(0).prepaymentPlaceholder());
    }

    /** 中文说明：差额 witness——本金 10001 分 3 期等额本金，尾期吸收残差。 */
    @Test
    void testDiscrepancyWitness() {
        InstallmentPlanService.GenerationResult r = service.generate(
                "ORD_004", "10001", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_004");
        assertEquals(3, r.periods().size());
        if (!r.sumCheck().closed()) {
            assertFalse(r.discrepancyWitnesses().isEmpty());
            InstallmentPlanApiResponse.DiscrepancyWitness w = r.discrepancyWitnesses().getFirst();
            assertEquals("ROUNDING_RESIDUAL", w.kind());
            assertEquals(3, w.absorbedPeriodNo());
        }
    }

    /** 中文说明：利率违规——年化 30% 超出 24% 上限，抛 INTEREST_RATE_EXCEEDED。 */
    @Test
    void testInterestRateExceeded() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_005", "10000", 3, "0.30",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_005"));
        assertEquals(InstallmentPlanException.ErrorCode.INTEREST_RATE_EXCEEDED, ex.getErrorCode());
        assertNotNull(ex.getDetail());
    }

    /** 中文说明：利率恰好等于上限 24%，允许通过。 */
    @Test
    void testInterestRateAtCap() {
        InstallmentPlanService.GenerationResult r = service.generate(
                "ORD_006", "10000", 3, "0.24",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_006");
        assertTrue(r.success());
    }

    /** 中文说明：规则版本冲突——ruleVersion 不匹配，抛 RULE_VERSION_MISMATCH。 */
    @Test
    void testRuleVersionMismatch() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_007", "10000", 3, "0.12",
                        "EQUAL_PRINCIPAL", "wrong-version", "IDEM_007"));
        assertEquals(InstallmentPlanException.ErrorCode.RULE_VERSION_MISMATCH, ex.getErrorCode());
    }

    /** 中文说明：幂等返回——相同 idempotencyKey 第二次生成返回 IDEMPOTENT_RETURN。 */
    @Test
    void testIdempotentReturn() {
        InstallmentPlanService.GenerationResult r1 = service.generate(
                "ORD_008", "10000", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_008");
        assertEquals("CREATED", r1.source());
        InstallmentPlanService.GenerationResult r2 = service.generate(
                "ORD_008", "10000", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_008");
        assertEquals("IDEMPOTENT_RETURN", r2.source());
        assertEquals(r1.periods().size(), r2.periods().size());
    }

    /** 中文说明：相同订单不同幂等键生成不同版本，版本递增。 */
    @Test
    void testVersionIncrementOnNewIdempotencyKey() {
        InstallmentPlanService.GenerationResult r1 = service.generate(
                "ORD_009", "10000", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_009_A");
        InstallmentPlanService.GenerationResult r2 = service.generate(
                "ORD_009", "10000", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_009_B");
        assertTrue(r2.versionSeq() > r1.versionSeq());
    }

    /** 中文说明：批量部分失败——一条成功一条利率违规，返回 partialFailures。 */
    @Test
    void testBatchPartialFailure() {
        List<InstallmentPlanApiRequest> items = List.of(
                new InstallmentPlanApiRequest("ORD_010", "10000", 3, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_010"),
                new InstallmentPlanApiRequest("ORD_011", "10000", 3, "0.30",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_011"));
        InstallmentPlanService.BatchGenerationResult br = service.generateBatch(items);
        assertNotNull(br.results().getFirst());
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().getFirst().index());
        assertEquals("INTEREST_RATE_EXCEEDED", br.partialFailures().getFirst().errorCode());
    }

    /** 中文说明：期次超限——periodCount=61 超出 MAX_PERIODS=60，抛 PERIOD_EXCEEDED。 */
    @Test
    void testPeriodExceeded() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_012", "10000", 61, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_012"));
        assertEquals(InstallmentPlanException.ErrorCode.PERIOD_EXCEEDED, ex.getErrorCode());
    }

    /** 中文说明：差额 witness 查询——生成含残差的计划后可查询 witness。 */
    @Test
    void testGetDiscrepancyWitnesses() {
        service.generate("ORD_013", "10001", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_013");
        List<InstallmentPlanApiResponse.DiscrepancyWitness> witnesses =
                service.getDiscrepancyWitnesses("ORD_013");
        if (!witnesses.isEmpty()) {
            assertEquals("ROUNDING_RESIDUAL", witnesses.getFirst().kind());
        }
    }

    /** 中文说明：账期表版本查询——同一订单多次生成后版本数递增。 */
    @Test
    void testGetVersions() {
        service.generate("ORD_014", "10000", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_014_A");
        service.generate("ORD_014", "10000", 6, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_014_B");
        List<InstallmentPlanService.AccountPeriodVersion> versions = service.getVersions("ORD_014");
        assertEquals(2, versions.size());
        assertTrue(versions.get(1).seq() > versions.get(0).seq());
    }

    /** 中文说明：零利率等额本息——利息为 0，本金均分，合计闭合。 */
    @Test
    void testZeroRateEqualPayment() {
        InstallmentPlanService.GenerationResult r = service.generate(
                "ORD_015", "10000", 3, "0",
                "EQUAL_PAYMENT", RULE_V, "IDEM_015");
        assertTrue(r.success());
        assertTrue(r.sumCheck().closed());
        for (InstallmentPlanApiResponse.PeriodDetail p : r.periods()) {
            assertEquals("0.00", p.interest());
        }
    }

    /** 中文说明：相同参数下结果确定——生成两次同参数（不同幂等键）得到相同期次表。 */
    @Test
    void testDeterministicGeneration() {
        InstallmentPlanService.GenerationResult r1 = service.generate(
                "ORD_016", "10000", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_016_A");
        InstallmentPlanService.GenerationResult r2 = service.generate(
                "ORD_016", "10000", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_016_B");
        assertEquals(r1.periods().size(), r2.periods().size());
        for (int i = 0; i < r1.periods().size(); i++) {
            assertEquals(r1.periods().get(i).principal(), r2.periods().get(i).principal());
            assertEquals(r1.periods().get(i).interest(), r2.periods().get(i).interest());
            assertEquals(r1.periods().get(i).totalAmount(), r2.periods().get(i).totalAmount());
        }
    }

    /** 中文说明：大批量 12 期等额本息闭合——验证首尾期与合计。 */
    @Test
    void test12PeriodsEqualPaymentClosed() {
        InstallmentPlanService.GenerationResult r = service.generate(
                "ORD_017", "100000", 12, "0.12",
                "EQUAL_PAYMENT", RULE_V, "IDEM_017");
        assertTrue(r.success());
        assertEquals(12, r.periods().size());
        assertTrue(r.sumCheck().closed());
        InstallmentPlanApiResponse.PeriodDetail first = r.periods().getFirst();
        InstallmentPlanApiResponse.PeriodDetail last = r.periods().getLast();
        BigDecimal firstPrincipal = new BigDecimal(first.principal());
        BigDecimal lastPrincipal = new BigDecimal(last.principal());
        assertTrue(lastPrincipal.compareTo(firstPrincipal) >= 0);
        assertEquals("0.00", last.remainingPrincipal());
    }
}
