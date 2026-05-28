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
 * 反洗钱大额交易识别边界条件单测。
 * 覆盖：阈值边界、负金额、超长字段、幂等键超长、批量边界、字段数边界。
 * 禁止使用 @DisplayName。
 */
class AmlAlertBoundaryTest {

    private final AmlAlertService service = new AmlAlertService();

    /** 中文说明：阈值边界——略低于阈值不触发。 */
    @Test
    void testThresholdBelowBoundary() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_001",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY - 0.01,
                AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY - 0.01,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertFalse(r.thresholdBreached());
        assertEquals("NO_ACTION", r.draftSubStatus());
    }

    /** 中文说明：阈值边界——等于阈值触发。 */
    @Test
    void testThresholdEqualsBoundary() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_002",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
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

    /** 中文说明：阈值边界——略高于阈值触发。 */
    @Test
    void testThresholdAboveBoundary() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_003",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY + 0.01,
                AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_CNY + 0.01,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertTrue(r.thresholdBreached());
        assertFalse(r.failureWitnesses().isEmpty());
    }

    /** 中文说明：外币阈值边界——略低于外币阈值不触发。 */
    @Test
    void testForeignThresholdBelowBoundary() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_004",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "USD",
                AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_FOREIGN - 0.01,
                AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_FOREIGN - 0.01,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertFalse(r.thresholdBreached());
    }

    /** 中文说明：外币阈值边界——等于外币阈值触发。 */
    @Test
    void testForeignThresholdEqualsBoundary() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_005",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "USD",
                AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_FOREIGN,
                AmlAlertLimits.LARGE_TRANSACTION_THRESHOLD_FOREIGN,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertTrue(r.thresholdBreached());
    }

    /** 中文说明：负金额抛 INVALID_REQUEST。 */
    @Test
    void testNegativeAmountInvalid() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_006",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                -0.01,
                100.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertException ex = assertThrows(AmlAlertException.class,
                () -> service.scan(req, false));
        assertEquals(AmlAlertException.ErrorCode.INVALID_REQUEST, ex.getErrorCode());
    }

    /** 中文说明：零金额不触发阈值。 */
    @Test
    void testZeroAmount() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_007",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                0.0,
                0.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertFalse(r.thresholdBreached());
        assertEquals("NO_ACTION", r.draftSubStatus());
    }

    /** 中文说明：超长 transactionId 抛 INVALID_REQUEST。 */
    @Test
    void testLongTransactionIdInvalid() {
        String longId = "A".repeat(AmlAlertLimits.MAX_TRANSACTION_ID_LEN + 1);
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                longId,
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                100.0,
                100.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertException ex = assertThrows(AmlAlertException.class,
                () -> service.scan(req, false));
        assertEquals(AmlAlertException.ErrorCode.INVALID_REQUEST, ex.getErrorCode());
    }

    /** 中文说明：transactionId 刚好达上限成功。 */
    @Test
    void testTransactionIdAtLimit() {
        String id = "A".repeat(AmlAlertLimits.MAX_TRANSACTION_ID_LEN);
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                id,
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                100.0,
                100.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertEquals(id, r.transactionId());
    }

    /** 中文说明：超长 currency 抛 INVALID_REQUEST。 */
    @Test
    void testLongCurrencyInvalid() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_008",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "USDD",
                100.0,
                100.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertException ex = assertThrows(AmlAlertException.class,
                () -> service.scan(req, false));
        assertEquals(AmlAlertException.ErrorCode.INVALID_REQUEST, ex.getErrorCode());
    }

    /** 中文说明：字段数刚好达上限不截断。 */
    @Test
    void testFieldCountAtLimit() {
        Map<String, String> fields = new HashMap<>();
        for (int i = 0; i < AmlAlertLimits.MAX_FIELDS_PER_TRANSACTION; i++) {
            fields.put("field_" + i, "value_" + i);
        }
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_009",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                100.0,
                100.0,
                "AUTO_MARK",
                fields,
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertFalse(r.fieldsTruncated());
        assertEquals(AmlAlertLimits.MAX_FIELDS_PER_TRANSACTION, r.fieldCount());
    }

    /** 中文说明：字段数超上限 1 个触发截断。 */
    @Test
    void testFieldCountExceededByOne() {
        Map<String, String> fields = new HashMap<>();
        for (int i = 0; i <= AmlAlertLimits.MAX_FIELDS_PER_TRANSACTION; i++) {
            fields.put("field_" + i, "value_" + i);
        }
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_010",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                100.0,
                100.0,
                "AUTO_MARK",
                fields,
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertTrue(r.fieldsTruncated());
        assertEquals(AmlAlertLimits.MAX_FIELDS_PER_TRANSACTION, r.fieldCount());
    }

    /** 中文说明：批量条数刚好达上限成功。 */
    @Test
    void testBatchSizeAtLimit() {
        List<AmlAlertApiRequest> items = new ArrayList<>();
        for (int i = 0; i < AmlAlertLimits.MAX_BATCH_SCAN; i++) {
            items.add(new AmlAlertApiRequest(
                    "TXN_" + i,
                    AmlAlertLimits.THRESHOLD_RULE_VERSION,
                    "BATCH_BND_002",
                    "2024-01-15",
                    "CNY",
                    100.0,
                    100.0,
                    "AUTO_MARK",
                    new HashMap<>(),
                    List.of(),
                    "COMPLIANCE_SYS_01"
            ));
        }
        AmlAlertService.BatchScanResult br = service.scanBatch(items);
        assertEquals(AmlAlertLimits.MAX_BATCH_SCAN, br.results().size());
        assertTrue(br.partialFailures().isEmpty());
    }

    /** 中文说明：批量条数超上限 1 个抛异常。 */
    @Test
    void testBatchSizeExceededByOne() {
        List<AmlAlertApiRequest> items = new ArrayList<>();
        for (int i = 0; i <= AmlAlertLimits.MAX_BATCH_SCAN; i++) {
            items.add(new AmlAlertApiRequest(
                    "TXN_" + i,
                    AmlAlertLimits.THRESHOLD_RULE_VERSION,
                    "BATCH_BND_002",
                    "2024-01-15",
                    "CNY",
                    100.0,
                    100.0,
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

    /** 中文说明：幂等键超长时截断，保证键长度可控。 */
    @Test
    void testIdempotencyKeyTruncated() {
        String longTransactionId = "A".repeat(AmlAlertLimits.MAX_TRANSACTION_ID_LEN);
        String longBatchId = "B".repeat(100);
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                longTransactionId,
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                longBatchId,
                "2024-01-15",
                "CNY",
                100.0,
                100.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertTrue(r.idempotencyKey().length() <= AmlAlertLimits.MAX_IDEMPOTENCY_KEY_LEN);
    }

    /** 中文说明：空字段 Map 不报错，fieldCount 为 0。 */
    @Test
    void testEmptyFieldsMap() {
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_011",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                100.0,
                100.0,
                "AUTO_MARK",
                new HashMap<>(),
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertEquals(0, r.fieldCount());
        assertFalse(r.fieldsTruncated());
    }

    /** 中文说明：字段值为 null 时被过滤。 */
    @Test
    void testNullFieldValueFiltered() {
        Map<String, String> fields = new HashMap<>();
        fields.put("validField", "validValue");
        fields.put("nullField", null);
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_012",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                100.0,
                100.0,
                "AUTO_MARK",
                fields,
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertEquals(1, r.fieldCount());
    }

    /** 中文说明：字段名为空时被过滤。 */
    @Test
    void testEmptyFieldNameFiltered() {
        Map<String, String> fields = new HashMap<>();
        fields.put("validField", "validValue");
        fields.put("", "emptyName");
        AmlAlertApiRequest req = new AmlAlertApiRequest(
                "TXN_BND_013",
                AmlAlertLimits.THRESHOLD_RULE_VERSION,
                "BATCH_BND_001",
                "2024-01-15",
                "CNY",
                100.0,
                100.0,
                "AUTO_MARK",
                fields,
                List.of(),
                "COMPLIANCE_SYS_01"
        );
        AmlAlertService.ScanResult r = service.scan(req, false);
        assertEquals(1, r.fieldCount());
    }
}
