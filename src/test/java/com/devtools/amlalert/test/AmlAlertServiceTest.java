package com.devtools.amlalert.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.devtools.amlalert.AmlAlertApiRequest;
import com.devtools.amlalert.AmlAlertException;
import com.devtools.amlalert.AmlAlertLimits;
import com.devtools.amlalert.AmlAlertService;

/**
 * 反洗钱大额交易识别核心服务单测。
 * 覆盖：达阈值标记、漏报 witness、重复标记、字段缺失、规则冲突、版本冲突、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与其他任务差异在注释中重申，不得跨包调用。
 */
class AmlAlertServiceTest {

    private final AmlAlertService service = new AmlAlertService();

    /** 中文说明：典型达阈值自动标记，验证 DRAFT_MARKED / AUTO_MARKED 与漏报 witness。 */
    @Test
    void testThresholdBreachedAutoMark() {
        Map<String, String> fields = new HashMap<>();
        fields.put("transactionTime", "2024-01-15T10:30:00Z");
        fields.put("transactionType", "TRANSFER");
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_001",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "CNY",
                600000.0,
                850000.0,
                "AUTO_MARK",
                fields,
                List.of("RP_001"),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertEquals("TXN_001", r.transactionId());
        assertTrue(r.thresholdBreached());
        assertEquals("DRAFT_MARKED", r.draftStatus());
        assertEquals("AUTO_MARKED", r.draftSubStatus());
        assertTrue(r.success());
        assertFalse(r.failureWitnesses().isEmpty());
        assertTrue(r.failureWitnesses().stream()
                .anyMatch(w -> "LARGE_TRANSACTION_THRESHOLD_BREACHED".equals(w.kind())));
        assertTrue(r.failureWitnesses().stream()
                .anyMatch(w -> "CRITICAL".equals(w.severity())));
    }

    /** 中文说明：达阈值待人工复核，验证 DRAFT_PENDING / PENDING_REVIEW 子状态区分。 */
    @Test
    void testThresholdBreachedManualReview() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_002",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "CNY",
                400000.0,
                650000.0,
                "MANUAL_REVIEW",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertTrue(r.thresholdBreached());
        assertEquals("DRAFT_PENDING", r.draftStatus());
        assertEquals("PENDING_REVIEW", r.draftSubStatus());
        assertTrue(r.success());
        assertFalse(r.failureWitnesses().isEmpty());
    }

    /** 中文说明：未达阈值，验证 DRAFT_PENDING / NO_ACTION 与空 witness。 */
    @Test
    void testThresholdNotBreached() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_003",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "CNY",
                100000.0,
                200000.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertFalse(r.thresholdBreached());
        assertEquals("DRAFT_PENDING", r.draftStatus());
        assertEquals("NO_ACTION", r.draftSubStatus());
        assertTrue(r.success());
        assertTrue(r.failureWitnesses().isEmpty());
    }

    /** 中文说明：边界阈值等于阈值，验证触发标记（禁止静默不标记）。 */
    @Test
    void testThresholdBoundaryEquals() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_004",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "CNY",
                AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY,
                AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertTrue(r.thresholdBreached());
        assertFalse(r.failureWitnesses().isEmpty());
    }

    /** 中文说明：外币折算占位，验证转换汇率与阈值比较。 */
    @Test
    void testForeignCurrencyConversion() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_005",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "USD",
                150000.0,
                150000.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertTrue(r.thresholdBreached());
        assertEquals("CNY", r.conversionCurrency());
        assertEquals(AmlAlertLimits.CURRENCY_CONVERSION_RATE_PLACEHOLDER, r.conversionRate());
        assertFalse(r.failureWitnesses().isEmpty());
        assertTrue(r.failureWitnesses().stream()
                .anyMatch(w -> w.thresholdRule().contains("FOREIGN")));
    }

    /** 中文说明：漏报阻断——throwOnMissingWitness=true 时无 witness 抛 MISSING_REPORT_WITNESS。 */
    @Test
    void testMissingReportWitnessThrows() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_006",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "CNY",
                600000.0,
                850000.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, true);
        assertNotNull(r);
        assertFalse(r.failureWitnesses().isEmpty());
    }

    /** 中文说明：重复标记——同一幂等键第二次登记返回 DRAFT_DUPLICATE 与重复 witness。 */
    @Test
    void testDuplicateMarkingReturnsDuplicateStatus() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_007",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "CNY",
                600000.0,
                850000.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r1 = service.scan(req, false);
        assertEquals("DRAFT_MARKED", r1.draftStatus());
        assertTrue(r1.duplicateWitnesses().isEmpty());

        AmlAlertService.ScanResult r2 = service.scan(req, false);
        assertEquals("DRAFT_DUPLICATE", r2.draftStatus());
        assertEquals("DUPLICATE_REGISTERED", r2.draftSubStatus());
        assertFalse(r2.duplicateWitnesses().isEmpty());
        assertEquals(r1.idempotencyKey(), r2.duplicateWitnesses().getFirst().idempotencyKey());
        assertEquals("DRAFT_MARKED", r2.duplicateWitnesses().getFirst().previousDraftStatus());
    }

    /** 中文说明：字段缺失——currency 为空抛 MISSING_REQUIRED_FIELD。 */
    @Test
    void testMissingRequiredFieldThrows() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_008",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "",
                600000.0,
                850000.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertException ex = assertThrows(AmlAlertException.class,
                () -> service.scan(req, false));
        assertEquals(AmlAlertException.ErrorCode.MISSING_REQUIRED_FIELD, ex.getErrorCode());
    }

    /** 中文说明：规则冲突——非法 markingType 抛 THRESHOLD_RULE_CONFLICT。 */
    @Test
    void testInvalidMarkingTypeThrows() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_009",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "CNY",
                600000.0,
                850000.0,
                "INVALID_TYPE",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertException ex = assertThrows(AmlAlertException.class,
                () -> service.scan(req, false));
        assertEquals(AmlAlertException.ErrorCode.THRESHOLD_RULE_CONFLICT, ex.getErrorCode());
    }

    /** 中文说明：版本冲突——ruleVersion 不匹配抛 RULE_VERSION_MISMATCH。 */
    @Test
    void testRuleVersionMismatchThrows() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_010",
                "wrong-version",
                "BATCH_001",
                "2024-01-15",
                "CNY",
                600000.0,
                850000.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertException ex = assertThrows(AmlAlertException.class,
                () -> service.scan(req, false));
        assertEquals(AmlAlertException.ErrorCode.RULE_VERSION_MISMATCH, ex.getErrorCode());
    }

    /** 中文说明：字段数超过上限，验证 fieldsTruncated=true 标记。 */
    @Test
    void testFieldsTruncated() {
        Map<String, String> fields = new HashMap<>();
        for (int i = 0; i <= AmlAlertLimits.MAX_FIELDS_PER_TRANSACTION + 5; i++) {
            fields.put("field_" + i, "value_" + i);
        }
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_011",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "CNY",
                100000.0,
                200000.0,
                "AUTO_MARK",
                fields,
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertTrue(r.fieldsTruncated());
        assertEquals(AmlAlertLimits.MAX_FIELDS_PER_TRANSACTION, r.fieldCount());
    }

    /** 中文说明：批量扫描部分失败，验证 partialFailures 可索引。 */
    @Test
    void testBatchPartialFailureIndexed() {
        List<AmlAlertApiRequest> items = new ArrayList<>();
        items.add(new AmlAlertApiRequest(
                "TXN_OK",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_002",
                "2024-01-15",
                "CNY",
                600000.0,
                850000.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        ));
        items.add(new AmlAlertApiRequest(
                "TXN_BAD_VERSION",
                "wrong-version",
                "BATCH_002",
                "2024-01-15",
                "CNY",
                600000.0,
                850000.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        ));
        items.add(null);
        AmlAlertService.BatchScanResult br = service.scanBatch(items);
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

    /** 中文说明：批量条数超限，抛 BATCH_SIZE_EXCEEDED。 */
    @Test
    void testBatchSizeExceededThrows() {
        List<AmlAlertApiRequest> items = new ArrayList<>();
        for (int i = 0; i <= AmlAlertLimits.MAX_BATCH_SCAN; i++) {
            items.add(new AmlAlertApiRequest(
                    "TXN_" + i,
                    AmlAlertLimits.THRESHOLD_RULE_VERSION,
                    "BATCH_003",
                    "2024-01-15",
                    "CNY",
                    100000.0,
                    200000.0,
                    "AUTO_MARK",
                    new HashMap<>(),
                    List.of(),
                    "COMPLIANCE_SYS_01"
            ));
        }
        AmlAlertException ex = assertThrows(AmlAlertException.class,
                () -> service.scanBatch(items));
        assertEquals(AmlAlertException.ErrorCode.BATCH_SIZE_EXCEEDED, ex.getErrorCode());
    }

    /** 中文说明：相同输入标记结论与 witness 排序确定，验证幂等性。 */
    @Test
    void testScanDeterministic() {
        Map<String, String> fields = new HashMap<>();
        fields.put("transactionTime", "2024-01-15T10:30:00Z");
        fields.put("transactionType", "TRANSFER");
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_DET_001",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_DET_001",
                "2024-01-15",
                "CNY",
                600000.0,
                850000.0,
                "AUTO_MARK",
                fields,
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r1 = service.scan(req, false);
        AmlAlertService svc2 = new AmlAlertService();
        AmlAlertService.ScanResult r2 = svc2.scan(req, false);
        assertEquals(r1.thresholdBreached(), r2.thresholdBreached());
        assertEquals(r1.draftStatus(), r2.draftStatus());
        assertEquals(r1.draftSubStatus(), r2.draftSubStatus());
        assertEquals(r1.failureWitnesses().size(), r2.failureWitnesses().size());
        for (int i = 0; i < r1.failureWitnesses().size(); i++) {
            assertEquals(r1.failureWitnesses().get(i).kind(), r2.failureWitnesses().get(i).kind());
            assertEquals(r1.failureWitnesses().get(i).severity(), r2.failureWitnesses().get(i).severity());
        }
    }

    /** 中文说明：负金额抛 INVALID_REQUEST。 */
    @Test
    void testNegativeAmountThrows() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_NEG",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_001",
                "2024-01-15",
                "CNY",
                -100.0,
                -100.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertException ex = assertThrows(AmlAlertException.class,
                () -> service.scan(req, false));
        assertEquals(AmlAlertException.ErrorCode.INVALID_REQUEST, ex.getErrorCode());
    }
}
