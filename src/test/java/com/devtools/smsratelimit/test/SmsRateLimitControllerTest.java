package com.devtools.smsratelimit.test;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SmsRateLimitControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testEvaluateSuccess() throws Exception {
        String requestBody = "{" +
                "\"phoneNumber\": \"+15551234567\"," +
                "\"deviceFingerprint\": \"device-contract-001\"," +
                "\"tenantId\": \"contract-tenant\"," +
                "\"businessScene\": \"LOGIN\"" +
                "}";

        mockMvc.perform(post("/api/smsratelimit/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allowed").value(true))
                .andExpect(jsonPath("$.data.reasonCode").value("ALLOWED"))
                .andExpect(jsonPath("$.data.ruleVersion").value("1.0.0"))
                .andExpect(jsonPath("$.data.hitDimensions", hasSize(0)))
                .andExpect(jsonPath("$.data.auditTraceId").exists())
                .andExpect(jsonPath("$.data.shadowMode").value(false));
    }

    @Test
    void testEvaluateRateLimited() throws Exception {
        String baseRequestBody = "{" +
                "\"phoneNumber\": \"+15557654321\"," +
                "\"deviceFingerprint\": \"device-contract-002\"," +
                "\"tenantId\": \"contract-tenant-2\"," +
                "\"businessScene\": \"REGISTER\"" +
                "}";

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/smsratelimit/evaluate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(baseRequestBody))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.allowed").value(true));
        }

        mockMvc.perform(post("/api/smsratelimit/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(baseRequestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allowed").value(false))
                .andExpect(jsonPath("$.data.reasonCode").value("PHONE_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.data.windowSnapshotHash").exists())
                .andExpect(jsonPath("$.data.coolDownRemainingSeconds").exists())
                .andExpect(jsonPath("$.data.hitDimensions", hasSize(greaterThanOrEqualTo(1))));
    }

    @Test
    void testEvaluateInvalidPhoneSegment() throws Exception {
        String requestBody = "{" +
                "\"phoneNumber\": \"12345678999\"," +
                "\"deviceFingerprint\": \"device-contract-003\"," +
                "\"tenantId\": \"contract-tenant-3\"," +
                "\"businessScene\": \"LOGIN\"" +
                "}";

        mockMvc.perform(post("/api/smsratelimit/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BLACKLISTED_PHONE"))
                .andExpect(jsonPath("$.reasonCode").value("INVALID_PHONE_SEGMENT"))
                .andExpect(jsonPath("$.errorDetail").exists());
    }

    @Test
    void testEvaluateInvalidPhoneFormat() throws Exception {
        String requestBody = "{" +
                "\"phoneNumber\": \"not-a-phone-number\"," +
                "\"deviceFingerprint\": \"device-contract-004\"," +
                "\"tenantId\": \"contract-tenant-4\"," +
                "\"businessScene\": \"LOGIN\"" +
                "}";

        mockMvc.perform(post("/api/smsratelimit/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PHONE_FORMAT"))
                .andExpect(jsonPath("$.reasonCode").value("INVALID_PHONE_SEGMENT"));
    }

    @Test
    void testEvaluateSupplierRetryableError() throws Exception {
        String requestBody = "{" +
                "\"phoneNumber\": \"+15551112222\"," +
                "\"deviceFingerprint\": \"supplier-device-001\"," +
                "\"tenantId\": \"supplier-tenant\"," +
                "\"businessScene\": \"LOGIN\"," +
                "\"supplierResponse\": \"QUOTA_EXCEEDED_TEMPORARY\"," +
                "\"isRetryableSupplierError\": true" +
                "}";

        mockMvc.perform(post("/api/smsratelimit/evaluate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allowed").value(false))
                .andExpect(jsonPath("$.data.reasonCode").value("SUPPLIER_RETRYABLE"))
                .andExpect(jsonPath("$.data.coolDownRemainingSeconds").value(60));
    }

    @Test
    void testGetPolicy() throws Exception {
        mockMvc.perform(get("/api/smsratelimit/policy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.ruleVersion").value("1.0.0"))
                .andExpect(jsonPath("$.data.phoneWindowSeconds").value(60))
                .andExpect(jsonPath("$.data.phoneLimitPerWindow").value(5))
                .andExpect(jsonPath("$.data.phoneBurstLimit").value(3))
                .andExpect(jsonPath("$.data.deviceWindowSeconds").value(60))
                .andExpect(jsonPath("$.data.deviceLimitPerWindow").value(10))
                .andExpect(jsonPath("$.data.deviceBurstLimit").value(5))
                .andExpect(jsonPath("$.data.tenantSceneWindowSeconds").value(60))
                .andExpect(jsonPath("$.data.tenantSceneLimitPerWindow").value(100))
                .andExpect(jsonPath("$.data.tenantSceneBurstLimit").value(20))
                .andExpect(jsonPath("$.data.tenantGlobalQps").value(1000))
                .andExpect(jsonPath("$.data.maxClockSkewMillis").value(5000))
                .andExpect(jsonPath("$.data.shadowMode").value(false))
                .andExpect(jsonPath("$.data.ruleHotUpdateLatencyMaxMillis").value(1000));
    }
}
