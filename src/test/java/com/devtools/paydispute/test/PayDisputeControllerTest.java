package com.devtools.paydispute.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.paydispute.PayDisputeController;
import com.devtools.paydispute.PayDisputeLimits;
import com.devtools.paydispute.PayDisputeService;

/**
 * 支付争议举证材料打包 HTTP 契约单测。
 * 覆盖：典型完备打包、部分缺失可提交、缺口阻断、版本冲突、批量部分失败。
 * 禁止使用 @DisplayName。
 * 业务实现仅限 com.devtools.paydispute 及其子包，单测仅限 com.devtools.paydispute.test 及其子包。
 */
@WebMvcTest(PayDisputeController.class)
@Import(PayDisputeService.class)
class PayDisputeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private static final String URL = "/api/pay-dispute/package";
    private static final String BATCH_URL = "/api/pay-dispute/package/batch";

    /**
     * 中文说明：典型完备打包成功——所有必选材料可达，
     * 返回 FULL_PACKAGE, hasGaps=false, gapWitnesses 为空。
     */
    @Test
    void testFullPackageSuccess() throws Exception {
        String body = "{"
                + "\"disputeId\":\"DISPUTE_HTTP_001\","
                + "\"materials\":["
                + "{\"materialType\":\"TRANSACTION_RECEIPT\",\"materialHash\":\"a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2\",\"materialName\":\"交易回单\",\"materialDesc\":\"desc\",\"required\":true,\"materialReachable\":true},"
                + "{\"materialType\":\"PAYMENT_CONFIRMATION\",\"materialHash\":\"b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3\",\"materialName\":\"支付确认\",\"materialDesc\":\"desc\",\"required\":true,\"materialReachable\":true}"
                + "],"
                + "\"packageBatchId\":\"BATCH_HTTP_001\","
                + "\"idempotencyKey\":\"IDEM_HTTP_001\","
                + "\"ruleVersion\":\"" + PayDisputeLimits.PACKAGE_RULE_VERSION + "\","
                + "\"allowPartialSubmission\":false"
                + "}";

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disputeId").value("DISPUTE_HTTP_001"))
                .andExpect(jsonPath("$.packageStatus").value("FULL_PACKAGE"))
                .andExpect(jsonPath("$.hasGaps").value(false))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.packageManifest").isArray())
                .andExpect(jsonPath("$.packageManifest.length()").value(2))
                .andExpect(jsonPath("$.gapWitnesses").isArray())
                .andExpect(jsonPath("$.gapWitnesses.length()").value(0))
                .andExpect(jsonPath("$.indexKey").exists())
                .andExpect(jsonPath("$.indexSummary").exists())
                .andExpect(jsonPath("$.ruleVersion").value(PayDisputeLimits.PACKAGE_RULE_VERSION))
                .andExpect(jsonPath("$.indexVersion").value(PayDisputeLimits.INDEX_VERSION));
    }

    /**
     * 中文说明：部分缺失可提交分支——必选材料不可达但 allowPartialSubmission=true，
     * 返回 PARTIAL_PACKAGE, hasGaps=true, gapWitnesses 非空。
     */
    @Test
    void testPartialPackageWithGapWitness() throws Exception {
        String body = "{"
                + "\"disputeId\":\"DISPUTE_HTTP_002\","
                + "\"materials\":["
                + "{\"materialType\":\"TRANSACTION_RECEIPT\",\"materialHash\":\"a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2\",\"materialName\":\"交易回单\",\"materialDesc\":\"desc\",\"required\":true,\"materialReachable\":true},"
                + "{\"materialType\":\"DELIVERY_PROOF\",\"materialHash\":\"0000000000000000000000000000000000000000000000000000000000000000\",\"materialName\":\"物流凭证\",\"materialDesc\":\"desc\",\"required\":true,\"materialReachable\":false}"
                + "],"
                + "\"packageBatchId\":\"BATCH_HTTP_002\","
                + "\"idempotencyKey\":\"IDEM_HTTP_002\","
                + "\"ruleVersion\":\"" + PayDisputeLimits.PACKAGE_RULE_VERSION + "\","
                + "\"allowPartialSubmission\":true"
                + "}";

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packageStatus").value("PARTIAL_PACKAGE"))
                .andExpect(jsonPath("$.hasGaps").value(true))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.gapWitnesses").isArray())
                .andExpect(jsonPath("$.gapWitnesses.length()").value(1))
                .andExpect(jsonPath("$.gapWitnesses[0].kind").value("MATERIAL_UNREACHABLE"))
                .andExpect(jsonPath("$.gapWitnesses[0].severity").value("ERROR"))
                .andExpect(jsonPath("$.gapWitnesses[0].materialType").value("DELIVERY_PROOF"))
                .andExpect(jsonPath("$.unreachableNotes").isArray())
                .andExpect(jsonPath("$.unreachableNotes.length()").value(1));
    }

    /**
     * 中文说明：缺口阻断分支——必选材料不可达且 allowPartialSubmission=false，
     * 返回 400 GAP_BLOCKED。
     */
    @Test
    void testGapBlockedBranch() throws Exception {
        String body = "{"
                + "\"disputeId\":\"DISPUTE_HTTP_003\","
                + "\"materials\":["
                + "{\"materialType\":\"TRANSACTION_RECEIPT\",\"materialHash\":\"a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2\",\"materialName\":\"交易回单\",\"materialDesc\":\"desc\",\"required\":true,\"materialReachable\":true},"
                + "{\"materialType\":\"DELIVERY_PROOF\",\"materialHash\":\"0000000000000000000000000000000000000000000000000000000000000000\",\"materialName\":\"物流凭证\",\"materialDesc\":\"desc\",\"required\":true,\"materialReachable\":false}"
                + "],"
                + "\"packageBatchId\":\"BATCH_HTTP_003\","
                + "\"idempotencyKey\":\"IDEM_HTTP_003\","
                + "\"ruleVersion\":\"" + PayDisputeLimits.PACKAGE_RULE_VERSION + "\","
                + "\"allowPartialSubmission\":false"
                + "}";

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("GAP_BLOCKED"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.detail").exists());
    }

    /**
     * 中文说明：版本冲突分支——ruleVersion 与 ACTIVE 版本不一致，
     * 返回 400 VERSION_CONFLICT。
     */
    @Test
    void testVersionConflictBranch() throws Exception {
        String body = "{"
                + "\"disputeId\":\"DISPUTE_HTTP_004\","
                + "\"materials\":["
                + "{\"materialType\":\"TRANSACTION_RECEIPT\",\"materialHash\":\"a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2\",\"materialName\":\"交易回单\",\"materialDesc\":\"desc\",\"required\":true,\"materialReachable\":true}"
                + "],"
                + "\"packageBatchId\":\"BATCH_HTTP_004\","
                + "\"idempotencyKey\":\"IDEM_HTTP_004\","
                + "\"ruleVersion\":\"wrong-version-v0.0.1\","
                + "\"allowPartialSubmission\":false"
                + "}";

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("VERSION_CONFLICT"))
                .andExpect(jsonPath("$.detail").value(
                        "expected=" + PayDisputeLimits.PACKAGE_RULE_VERSION + ", actual=wrong-version-v0.0.1"));
    }

    /**
     * 中文说明：批量部分失败——第一条成功，第二条材料类型非法，
     * 返回 results=[result, null] 和 partialFailures 包含 index=1。
     */
    @Test
    void testBatchPartialFailure() throws Exception {
        String body = "{"
                + "\"items\":["
                + "{"
                + "\"disputeId\":\"DISPUTE_HTTP_005\","
                + "\"materials\":[{\"materialType\":\"TRANSACTION_RECEIPT\",\"materialHash\":\"a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2\",\"materialName\":\"交易回单\",\"required\":true,\"materialReachable\":true}],"
                + "\"packageBatchId\":\"BATCH_HTTP_005\","
                + "\"idempotencyKey\":\"IDEM_HTTP_005\","
                + "\"ruleVersion\":\"" + PayDisputeLimits.PACKAGE_RULE_VERSION + "\","
                + "\"allowPartialSubmission\":false"
                + "},"
                + "{"
                + "\"disputeId\":\"DISPUTE_HTTP_006\","
                + "\"materials\":[{\"materialType\":\"INVALID_TYPE\",\"materialHash\":\"b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2c3\",\"materialName\":\"无效材料\",\"required\":true,\"materialReachable\":true}],"
                + "\"packageBatchId\":\"BATCH_HTTP_005\","
                + "\"idempotencyKey\":\"IDEM_HTTP_006\","
                + "\"ruleVersion\":\"" + PayDisputeLimits.PACKAGE_RULE_VERSION + "\","
                + "\"allowPartialSubmission\":false"
                + "}"
                + "]"
                + "}";

        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].disputeId").value("DISPUTE_HTTP_005"))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("MATERIAL_TYPE_ILLEGAL"));
    }

    /**
     * 中文说明：空批量返回——items 为空数组，返回空 results 和空 partialFailures。
     */
    @Test
    void testEmptyBatch() throws Exception {
        String body = "{\"items\":[]}";

        mockMvc.perform(post(BATCH_URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(0))
                .andExpect(jsonPath("$.partialFailures").isArray())
                .andExpect(jsonPath("$.partialFailures.length()").value(0));
    }

    /**
     * 中文说明：材料类型非法返回 400 MATERIAL_TYPE_ILLEGAL。
     */
    @Test
    void testMaterialTypeIllegal() throws Exception {
        String body = "{"
                + "\"disputeId\":\"DISPUTE_HTTP_007\","
                + "\"materials\":[{\"materialType\":\"INVALID_TYPE\",\"materialHash\":\"a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2\",\"materialName\":\"无效材料\",\"required\":true,\"materialReachable\":true}],"
                + "\"packageBatchId\":\"BATCH_HTTP_007\","
                + "\"idempotencyKey\":\"IDEM_HTTP_007\","
                + "\"ruleVersion\":\"" + PayDisputeLimits.PACKAGE_RULE_VERSION + "\","
                + "\"allowPartialSubmission\":false"
                + "}";

        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MATERIAL_TYPE_ILLEGAL"));
    }

    /**
     * 中文说明：幂等返回——相同 idempotencyKey 重复请求返回相同结果。
     */
    @Test
    void testIdempotentReturn() throws Exception {
        String body = "{"
                + "\"disputeId\":\"DISPUTE_HTTP_008\","
                + "\"materials\":[{\"materialType\":\"TRANSACTION_RECEIPT\",\"materialHash\":\"a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6e7f8a9b0c1d2e3f4a5b6c7d8e9f0a1b2\",\"materialName\":\"交易回单\",\"required\":true,\"materialReachable\":true}],"
                + "\"packageBatchId\":\"BATCH_HTTP_008\","
                + "\"idempotencyKey\":\"IDEM_HTTP_008\","
                + "\"ruleVersion\":\"" + PayDisputeLimits.PACKAGE_RULE_VERSION + "\","
                + "\"allowPartialSubmission\":false"
                + "}";

        String r1 = mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String r2 = mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertEquals(r1, r2);
    }

    private static String escapeJson(String s) {
        return s.replace("\"", "\\\"");
    }
}
