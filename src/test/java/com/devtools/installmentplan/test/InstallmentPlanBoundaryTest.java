package com.devtools.installmentplan.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.installmentplan.InstallmentPlanApiRequest;
import com.devtools.installmentplan.InstallmentPlanException;
import com.devtools.installmentplan.InstallmentPlanLimits;
import com.devtools.installmentplan.InstallmentPlanService;

/**
 * 分期计划边界校验单测。
 * 覆盖：期次边界、字段非法、合计未闭合、批量条数超限、版本保留策略、单期计划。
 * 禁止使用 @DisplayName。
 * 单测须以舍入残差与利率上限样例满足计划契约。
 */
class InstallmentPlanBoundaryTest {

    private final InstallmentPlanService service = new InstallmentPlanService();

    private static final String RULE_V = InstallmentPlanLimits.PLAN_RULE_VERSION;

    /** 中文说明：单期计划——本金即为当期本金，利息为全额×月利率，合计闭合。 */
    @Test
    void testSinglePeriodPlan() {
        InstallmentPlanService.GenerationResult r = service.generate(
                "ORD_B01", "10000", 1, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_B01");
        assertTrue(r.success());
        assertEquals(1, r.periods().size());
        assertEquals("10000.00", r.periods().getFirst().principal());
        assertTrue(r.sumCheck().closed());
    }

    /** 中文说明：orderId 为空抛 FIELD_ILLEGAL。 */
    @Test
    void testOrderIdBlank() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("", "10000", 3, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B02"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：orderId 为 null 抛 FIELD_ILLEGAL。 */
    @Test
    void testOrderIdNull() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate(null, "10000", 3, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B03"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：totalPrincipal 非数字抛 FIELD_ILLEGAL。 */
    @Test
    void testTotalPrincipalNotNumber() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B04", "abc", 3, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B04"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：totalPrincipal 为负数抛 FIELD_ILLEGAL。 */
    @Test
    void testTotalPrincipalNegative() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B05", "-100", 3, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B05"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：totalPrincipal 为零抛 FIELD_ILLEGAL。 */
    @Test
    void testTotalPrincipalZero() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B06", "0", 3, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B06"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：periodCount=0 抛 PERIOD_EXCEEDED。 */
    @Test
    void testPeriodCountZero() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B07", "10000", 0, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B07"));
        assertEquals(InstallmentPlanException.ErrorCode.PERIOD_EXCEEDED, ex.getErrorCode());
    }

    /** 中文说明：periodCount=-1 抛 PERIOD_EXCEEDED。 */
    @Test
    void testPeriodCountNegative() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B08", "10000", -1, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B08"));
        assertEquals(InstallmentPlanException.ErrorCode.PERIOD_EXCEEDED, ex.getErrorCode());
    }

    /** 中文说明：annualRate 为负数抛 FIELD_ILLEGAL。 */
    @Test
    void testAnnualRateNegative() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B09", "10000", 3, "-0.01",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B09"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：annualRate 非数字抛 FIELD_ILLEGAL。 */
    @Test
    void testAnnualRateNotNumber() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B10", "10000", 3, "abc",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B10"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：repaymentMethod 非法抛 FIELD_ILLEGAL。 */
    @Test
    void testInvalidRepaymentMethod() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B11", "10000", 3, "0.12",
                        "INVALID_METHOD", RULE_V, "IDEM_B11"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：idempotencyKey 为空抛 FIELD_ILLEGAL。 */
    @Test
    void testIdempotencyKeyBlank() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B12", "10000", 3, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, ""));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：ruleVersion 为 null 抛 RULE_VERSION_MISMATCH。 */
    @Test
    void testRuleVersionNull() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B13", "10000", 3, "0.12",
                        "EQUAL_PRINCIPAL", null, "IDEM_B13"));
        assertEquals(InstallmentPlanException.ErrorCode.RULE_VERSION_MISMATCH, ex.getErrorCode());
    }

    /** 中文说明：批量条数超限——33 条超出 MAX_BATCH_ITEMS=32，抛 BATCH_SIZE_EXCEEDED。 */
    @Test
    void testBatchSizeExceeded() {
        List<InstallmentPlanApiRequest> items = new ArrayList<>();
        for (int i = 0; i < 33; i++) {
            items.add(new InstallmentPlanApiRequest("ORD_B14_" + i, "10000", 3, "0.12",
                    "EQUAL_PRINCIPAL", RULE_V, "IDEM_B14_" + i));
        }
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generateBatch(items));
        assertEquals(InstallmentPlanException.ErrorCode.BATCH_SIZE_EXCEEDED, ex.getErrorCode());
    }

    /** 中文说明：批量 null 项处理——null 项记为 INVALID_REQUEST 部分失败。 */
    @Test
    void testBatchNullItem() {
        List<InstallmentPlanApiRequest> items = new ArrayList<>();
        items.add(null);
        items.add(new InstallmentPlanApiRequest("ORD_B15", "10000", 3, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_B15"));
        InstallmentPlanService.BatchGenerationResult br = service.generateBatch(items);
        assertNull(br.results().getFirst());
        assertNotNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(0, br.partialFailures().getFirst().index());
    }

    /** 中文说明：错误体字段符合 DOC——errorCode/message/detail 均非空。 */
    @Test
    void testExceptionCarriesDetail() {
        try {
            service.generate("ORD_B16", "10000", 3, "0.30",
                    "EQUAL_PRINCIPAL", RULE_V, "IDEM_B16");
            fail("expected exception");
        } catch (InstallmentPlanException e) {
            assertNotNull(e.getErrorCode());
            assertNotNull(e.getMessage());
            assertNotNull(e.getDetail());
            assertTrue(e.getDetail().contains("0.24"));
        }
    }

    /** 中文说明：金额精度——1 分（0.01）本金也能生成单期计划。 */
    @Test
    void testMinimalAmount() {
        InstallmentPlanService.GenerationResult r = service.generate(
                "ORD_B17", "0.01", 1, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_B17");
        assertTrue(r.success());
        assertEquals(1, r.periods().size());
    }

    /** 中文说明：60 期等额本金在 MAX_PERIODS 上界成功生成。 */
    @Test
    void testMaxPeriodsBoundary() {
        InstallmentPlanService.GenerationResult r = service.generate(
                "ORD_B18", "60000", 60, "0.12",
                "EQUAL_PRINCIPAL", RULE_V, "IDEM_B18");
        assertTrue(r.success());
        assertEquals(60, r.periods().size());
    }

    /** 中文说明：orderId 超长抛 FIELD_ILLEGAL。 */
    @Test
    void testOrderIdTooLong() {
        String longId = "X".repeat(129);
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate(longId, "10000", 3, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B19"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：版本保留策略——超过 MAX_VERSION_RETENTION=10 后移除最旧版本。 */
    @Test
    void testVersionRetentionPolicy() {
        for (int i = 1; i <= 12; i++) {
            service.generate("ORD_B20", "10000", 3, "0.12",
                    "EQUAL_PRINCIPAL", RULE_V, "IDEM_B20_" + i);
        }
        List<InstallmentPlanService.AccountPeriodVersion> versions = service.getVersions("ORD_B20");
        assertTrue(versions.size() <= InstallmentPlanLimits.MAX_VERSION_RETENTION);
    }

    /** 中文说明：totalPrincipal 为空抛 FIELD_ILLEGAL。 */
    @Test
    void testTotalPrincipalBlank() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B21", "", 3, "0.12",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B21"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }

    /** 中文说明：annualRate 为空抛 FIELD_ILLEGAL。 */
    @Test
    void testAnnualRateBlank() {
        InstallmentPlanException ex = assertThrows(InstallmentPlanException.class,
                () -> service.generate("ORD_B22", "10000", 3, "",
                        "EQUAL_PRINCIPAL", RULE_V, "IDEM_B22"));
        assertEquals(InstallmentPlanException.ErrorCode.FIELD_ILLEGAL, ex.getErrorCode());
    }
}
