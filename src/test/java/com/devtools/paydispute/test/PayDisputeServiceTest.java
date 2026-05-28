package com.devtools.paydispute.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.paydispute.PayDisputeApiRequest;
import com.devtools.paydispute.PayDisputeException;
import com.devtools.paydispute.PayDisputeLimits;
import com.devtools.paydispute.PayDisputeService;

/**
 * 支付争议举证材料打包核心服务单测。
 * 覆盖：完备打包、缺口 witness、材料不可达、版本冲突、索引失败、批量部分失败。
 * 禁止使用 @DisplayName。
 * 业务实现仅限 com.devtools.paydispute 及其子包，单测仅限 com.devtools.paydispute.test 及其子包。
 */
class PayDisputeServiceTest {

    private final PayDisputeService service = new PayDisputeService();

    /**
     * 中文说明：典型完备打包，验证 packageStatus=FULL_PACKAGE, hasGaps=false，
     * 哈希占位、索引截断、打包幂等键与最坏情况材料数上界正确。
     */
    @Test
    void testFullPackageSuccess() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true),
                new PayDisputeApiRequest.MaterialItem(
                        "PAYMENT_CONFIRMATION",
                        "b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3",
                        "支付确认",
                        "desc",
                        true,
                        true)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_001",
                materials,
                "BATCH_001",
                "IDEM_001",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeService.PackageResult r = service.packageDispute(req, false);

        assertTrue(r.success());
        assertEquals("FULL_PACKAGE", r.packageStatus());
        assertFalse(r.hasGaps());
        assertEquals(2, r.packageManifest().size());
        assertTrue(r.gapWitnesses().isEmpty());
        assertTrue(r.unreachableNotes().isEmpty());
        assertEquals("DISPUTE_001", r.disputeId());
        assertEquals(PayDisputeLimits.PACKAGE_RULE_VERSION, r.ruleVersion());
        assertEquals(PayDisputeLimits.INDEX_VERSION, r.indexVersion());
        assertNotNull(r.indexKey());
        assertNotNull(r.indexSummary());
        assertEquals(16, r.indexSummary().length());
    }

    /**
     * 中文说明：部分缺失可提交，验证 packageStatus=PARTIAL_PACKAGE, hasGaps=true，
     * gapWitnesses 列出必选材料缺失，禁止静默标记完备。
     */
    @Test
    void testPartialPackageWithGapWitness() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true),
                new PayDisputeApiRequest.MaterialItem(
                        "DELIVERY_PROOF",
                        "0000000000000000000000000000000000000000000000000000000000000000",
                        "物流凭证",
                        "desc",
                        true,
                        false)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_002",
                materials,
                "BATCH_002",
                "IDEM_002",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                true);

        PayDisputeService.PackageResult r = service.packageDispute(req, false);

        assertTrue(r.success());
        assertEquals("PARTIAL_PACKAGE", r.packageStatus());
        assertTrue(r.hasGaps());
        assertEquals(1, r.packageManifest().size());
        assertEquals(1, r.gapWitnesses().size());
        assertEquals(1, r.unreachableNotes().size());
        assertEquals("MATERIAL_UNREACHABLE", r.gapWitnesses().getFirst().kind());
        assertEquals("ERROR", r.gapWitnesses().getFirst().severity());
        assertEquals("DELIVERY_PROOF", r.gapWitnesses().getFirst().materialType());
    }

    /**
     * 中文说明：缺口阻断，allowPartialSubmission=false 时必选材料缺失抛 GAP_BLOCKED 异常，
     * 不静默返回完成状态。
     */
    @Test
    void testGapBlockedThrowsException() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true),
                new PayDisputeApiRequest.MaterialItem(
                        "DELIVERY_PROOF",
                        "0000000000000000000000000000000000000000000000000000000000000000",
                        "物流凭证",
                        "desc",
                        true,
                        false)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_003",
                materials,
                "BATCH_003",
                "IDEM_003",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeException ex = assertThrows(PayDisputeException.class,
                () -> service.packageDispute(req, false));
        assertEquals(PayDisputeException.ErrorCode.GAP_BLOCKED, ex.getErrorCode());
    }

    /**
     * 中文说明：非必选材料不可达，不触发 gapWitness，仅记录 unreachableNotes。
     */
    @Test
    void testOptionalMaterialUnreachableNoGap() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true),
                new PayDisputeApiRequest.MaterialItem(
                        "COMMUNICATION_LOG",
                        "0000000000000000000000000000000000000000000000000000000000000000",
                        "沟通记录",
                        "desc",
                        false,
                        false)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_004",
                materials,
                "BATCH_004",
                "IDEM_004",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeService.PackageResult r = service.packageDispute(req, false);

        assertEquals("FULL_PACKAGE", r.packageStatus());
        assertFalse(r.hasGaps());
        assertTrue(r.gapWitnesses().isEmpty());
        assertEquals(1, r.unreachableNotes().size());
        assertEquals("COMMUNICATION_LOG", r.unreachableNotes().getFirst().materialType());
    }

    /**
     * 中文说明：版本冲突，ruleVersion 与 ACTIVE 版本不一致抛 VERSION_CONFLICT。
     */
    @Test
    void testVersionConflictThrowsException() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_005",
                materials,
                "BATCH_005",
                "IDEM_005",
                "wrong-version-v0.0.1",
                false);

        PayDisputeException ex = assertThrows(PayDisputeException.class,
                () -> service.packageDispute(req, false));
        assertEquals(PayDisputeException.ErrorCode.VERSION_CONFLICT, ex.getErrorCode());
    }

    /**
     * 中文说明：模拟索引写入失败，抛 INDEX_WRITE_FAILED 异常。
     */
    @Test
    void testIndexWriteFailureThrowsException() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_006",
                materials,
                "BATCH_006",
                "IDEM_006",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeException ex = assertThrows(PayDisputeException.class,
                () -> service.packageDispute(req, true));
        assertEquals(PayDisputeException.ErrorCode.INDEX_WRITE_FAILED, ex.getErrorCode());
    }

    /**
     * 中文说明：批量打包部分失败，验证 results 与 items 等长，失败项 null 占位，
     * partialFailures 正确记录 (index, code, message)。
     */
    @Test
    void testBatchPartialFailure() {
        PayDisputeApiRequest goodReq = new PayDisputeApiRequest(
                "DISPUTE_007",
                List.of(new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true)),
                "BATCH_007",
                "IDEM_007",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeApiRequest badReq = new PayDisputeApiRequest(
                "DISPUTE_008",
                List.of(new PayDisputeApiRequest.MaterialItem(
                        "INVALID_TYPE",
                        "b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3",
                        "无效材料",
                        "desc",
                        true,
                        true)),
                "BATCH_007",
                "IDEM_008",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeService.BatchResult br = service.packageBatch(List.of(goodReq, badReq));

        assertEquals(2, br.results().size());
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().getFirst().index());
        assertEquals(PayDisputeException.ErrorCode.MATERIAL_TYPE_ILLEGAL.name(),
                br.partialFailures().getFirst().errorCode());
    }

    /**
     * 中文说明：批量条数超出上界 MAX_BATCH_ITEMS，抛 BATCH_SIZE_EXCEEDED。
     */
    @Test
    void testBatchSizeExceeded() {
        List<PayDisputeApiRequest> items = new ArrayList<>();
        for (int i = 0; i <= PayDisputeLimits.MAX_BATCH_ITEMS; i++) {
            items.add(new PayDisputeApiRequest(
                    "DISPUTE_" + i,
                    List.of(),
                    "BATCH_009",
                    "IDEM_" + i,
                    PayDisputeLimits.PACKAGE_RULE_VERSION,
                    false));
        }

        PayDisputeException ex = assertThrows(PayDisputeException.class,
                () -> service.packageBatch(items));
        assertEquals(PayDisputeException.ErrorCode.BATCH_SIZE_EXCEEDED, ex.getErrorCode());
    }

    /**
     * 中文说明：单争议材料数超出上界 MAX_MATERIALS_PER_DISPUTE，抛 MATERIAL_COUNT_EXCEEDED。
     */
    @Test
    void testMaterialCountExceeded() {
        List<PayDisputeApiRequest.MaterialItem> materials = new ArrayList<>();
        for (int i = 0; i <= PayDisputeLimits.MAX_MATERIALS_PER_DISPUTE; i++) {
            materials.add(new PayDisputeApiRequest.MaterialItem(
                    "TRANSACTION_RECEIPT",
                    "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                    "材料_" + i,
                    "desc",
                    false,
                    true));
        }
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_010",
                materials,
                "BATCH_010",
                "IDEM_010",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeException ex = assertThrows(PayDisputeException.class,
                () -> service.packageDispute(req, false));
        assertEquals(PayDisputeException.ErrorCode.MATERIAL_COUNT_EXCEEDED, ex.getErrorCode());
    }

    /**
     * 中文说明：材料类型不在锁定子集内，抛 MATERIAL_TYPE_ILLEGAL。
     */
    @Test
    void testMaterialTypeIllegal() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "INVALID_TYPE",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "无效材料",
                        "desc",
                        true,
                        true)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_011",
                materials,
                "BATCH_011",
                "IDEM_011",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeException ex = assertThrows(PayDisputeException.class,
                () -> service.packageDispute(req, false));
        assertEquals(PayDisputeException.ErrorCode.MATERIAL_TYPE_ILLEGAL, ex.getErrorCode());
    }

    /**
     * 中文说明：幂等返回，相同 idempotencyKey 重复请求返回已有结果，不重复打包。
     */
    @Test
    void testIdempotentReturn() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_012",
                materials,
                "BATCH_012",
                "IDEM_012",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeService.PackageResult r1 = service.packageDispute(req, false);
        PayDisputeService.PackageResult r2 = service.packageDispute(req, false);

        assertSame(r1, r2);
    }

    /**
     * 中文说明：幂等冲突，相同 idempotencyKey 但请求内容不同抛 IDEMPOTENT_CONFLICT。
     */
    @Test
    void testIdempotentConflict() {
        List<PayDisputeApiRequest.MaterialItem> materials1 = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true)
        );
        PayDisputeApiRequest req1 = new PayDisputeApiRequest(
                "DISPUTE_013",
                materials1,
                "BATCH_013",
                "IDEM_013",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        List<PayDisputeApiRequest.MaterialItem> materials2 = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "PAYMENT_CONFIRMATION",
                        "b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3",
                        "支付确认",
                        "desc",
                        true,
                        true)
        );
        PayDisputeApiRequest req2 = new PayDisputeApiRequest(
                "DISPUTE_013",
                materials2,
                "BATCH_013",
                "IDEM_013",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        service.packageDispute(req1, false);
        PayDisputeException ex = assertThrows(PayDisputeException.class,
                () -> service.packageDispute(req2, false));
        assertEquals(PayDisputeException.ErrorCode.IDEMPOTENT_CONFLICT, ex.getErrorCode());
    }

    /**
     * 中文说明：清单排序确定性，相同材料不同输入顺序，输出清单按 materialType 升序排序确定。
     */
    @Test
    void testManifestOrderDeterministic() {
        List<PayDisputeApiRequest.MaterialItem> materials1 = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true),
                new PayDisputeApiRequest.MaterialItem(
                        "PAYMENT_CONFIRMATION",
                        "b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3",
                        "支付确认",
                        "desc",
                        true,
                        true)
        );

        List<PayDisputeApiRequest.MaterialItem> materials2 = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "PAYMENT_CONFIRMATION",
                        "b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3",
                        "支付确认",
                        "desc",
                        true,
                        true),
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true)
        );

        PayDisputeApiRequest req1 = new PayDisputeApiRequest(
                "DISPUTE_014",
                materials1,
                "BATCH_014",
                "IDEM_014",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);
        PayDisputeApiRequest req2 = new PayDisputeApiRequest(
                "DISPUTE_015",
                materials2,
                "BATCH_014",
                "IDEM_015",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeService.PackageResult r1 = service.packageDispute(req1, false);
        PayDisputeService.PackageResult r2 = service.packageDispute(req2, false);

        assertEquals(r1.packageManifest().size(), r2.packageManifest().size());
        for (int i = 0; i < r1.packageManifest().size(); i++) {
            assertEquals(r1.packageManifest().get(i).materialType(),
                    r2.packageManifest().get(i).materialType());
        }
        assertEquals("PAYMENT_CONFIRMATION", r1.packageManifest().get(0).materialType());
        assertEquals("TRANSACTION_RECEIPT", r1.packageManifest().get(1).materialType());
    }

    /**
     * 中文说明：索引摘要确定性，相同争议、规则版本与材料清单下 indexSummary 确定。
     */
    @Test
    void testIndexSummaryDeterministic() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true),
                new PayDisputeApiRequest.MaterialItem(
                        "PAYMENT_CONFIRMATION",
                        "b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3",
                        "支付确认",
                        "desc",
                        true,
                        true)
        );
        PayDisputeApiRequest req1 = new PayDisputeApiRequest(
                "DISPUTE_016",
                materials,
                "BATCH_016",
                "IDEM_016",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);
        PayDisputeApiRequest req2 = new PayDisputeApiRequest(
                "DISPUTE_016",
                materials,
                "BATCH_016",
                "IDEM_017",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeService.PackageResult r1 = service.packageDispute(req1, false);
        PayDisputeService.PackageResult r2 = service.packageDispute(req2, false);

        assertEquals(r1.indexSummary(), r2.indexSummary());
        assertEquals(r1.indexKey(), r2.indexKey());
    }

    /**
     * 中文说明：gapWitnesses 超过 MAX_GAP_WITNESSES 时按 materialType 升序截断。
     * 通过重复添加相同类型的材料（使用不同名称）来创建超过 MAX_GAP_WITNESSES 的 gap 条目。
     */
    @Test
    void testGapWitnessesTruncated() {
        List<PayDisputeApiRequest.MaterialItem> materials = new ArrayList<>();
        List<String> types = new ArrayList<>(service.getAllowedMaterialTypes());
        for (int i = 0; i < PayDisputeLimits.MAX_GAP_WITNESSES + 5; i++) {
            String type = types.get(i % types.size());
            materials.add(new PayDisputeApiRequest.MaterialItem(
                    type,
                    "0000000000000000000000000000000000000000000000000000000000000000",
                    "材料_" + i,
                    "desc",
                    true,
                    false));
        }
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_018",
                materials,
                "BATCH_018",
                "IDEM_018",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                true);

        PayDisputeService.PackageResult r = service.packageDispute(req, false);

        assertEquals(PayDisputeLimits.MAX_GAP_WITNESSES, r.gapWitnesses().size());
        for (int i = 1; i < r.gapWitnesses().size(); i++) {
            assertTrue(r.gapWitnesses().get(i - 1).materialType()
                    .compareTo(r.gapWitnesses().get(i).materialType()) <= 0);
        }
    }

    /**
     * 中文说明：缺失必填字段 disputeId 抛 INVALID_REQUEST。
     */
    @Test
    void testMissingDisputeId() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "",
                materials,
                "BATCH_019",
                "IDEM_019",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeException ex = assertThrows(PayDisputeException.class,
                () -> service.packageDispute(req, false));
        assertEquals(PayDisputeException.ErrorCode.INVALID_REQUEST, ex.getErrorCode());
    }

    /**
     * 中文说明：材料 hash 长度不对（非 64 字符）抛 INVALID_REQUEST。
     */
    @Test
    void testInvalidHashLength() {
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "short-hash",
                        "交易回单",
                        "desc",
                        true,
                        true)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_020",
                materials,
                "BATCH_020",
                "IDEM_020",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeException ex = assertThrows(PayDisputeException.class,
                () -> service.packageDispute(req, false));
        assertEquals(PayDisputeException.ErrorCode.INVALID_REQUEST, ex.getErrorCode());
    }

    /**
     * 中文说明：材料元数据字节超出上界抛 METADATA_SIZE_EXCEEDED。
     */
    @Test
    void testMetadataSizeExceeded() {
        String longDesc = "x".repeat(PayDisputeLimits.MAX_MATERIAL_METADATA_BYTES + 1);
        List<PayDisputeApiRequest.MaterialItem> materials = List.of(
                new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        longDesc,
                        true,
                        true)
        );
        PayDisputeApiRequest req = new PayDisputeApiRequest(
                "DISPUTE_021",
                materials,
                "BATCH_021",
                "IDEM_021",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        PayDisputeException ex = assertThrows(PayDisputeException.class,
                () -> service.packageDispute(req, false));
        assertEquals(PayDisputeException.ErrorCode.METADATA_SIZE_EXCEEDED, ex.getErrorCode());
    }

    /**
     * 中文说明：批量请求含 null 项，partialFailures 正确记录下标。
     * 使用 ArrayList 而非 List.of() 因为后者不允许 null 元素。
     */
    @Test
    void testBatchWithNullItem() {
        PayDisputeApiRequest goodReq = new PayDisputeApiRequest(
                "DISPUTE_022",
                List.of(new PayDisputeApiRequest.MaterialItem(
                        "TRANSACTION_RECEIPT",
                        "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2",
                        "交易回单",
                        "desc",
                        true,
                        true)),
                "BATCH_022",
                "IDEM_022",
                PayDisputeLimits.PACKAGE_RULE_VERSION,
                false);

        List<PayDisputeApiRequest> items = new ArrayList<>();
        items.add(goodReq);
        items.add(null);
        PayDisputeService.BatchResult br = service.packageBatch(items);

        assertEquals(2, br.results().size());
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertEquals(1, br.partialFailures().size());
        assertEquals(1, br.partialFailures().getFirst().index());
        assertEquals(PayDisputeException.ErrorCode.INVALID_REQUEST.name(),
                br.partialFailures().getFirst().errorCode());
    }
}
