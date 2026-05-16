package com.devtools.imagebatch.test;

import static org.junit.jupiter.api.Assertions.*;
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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * HTTP 契约测试。
 * 
 * 覆盖：典型成功批提交、预算拒绝分支、策略拒绝分支。
 */
@SpringBootTest
@AutoConfigureMockMvc
class ImageBatchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testSubmit_Success_SmallBatch() throws Exception {
        String requestBody = """
                {
                  "inputs": [
                    {
                      "id": "0",
                      "storageRef": "s3://images/img-001.jpg",
                      "digest": "sha256:abc123",
                      "declaredWidth": 1920,
                      "declaredHeight": 1080,
                      "declaredMimeType": "image/jpeg"
                    },
                    {
                      "id": "1",
                      "storageRef": "s3://images/img-002.jpg",
                      "digest": "sha256:def456",
                      "declaredWidth": 1280,
                      "declaredHeight": 720,
                      "declaredMimeType": "image/jpeg"
                    }
                  ],
                  "policy": {
                    "policyVersion": "1.0.0",
                    "randomSeed": 12345,
                    "resize": {
                      "maxLongEdgePixels": 1024,
                      "maintainAspectRatio": true
                    },
                    "outputFormat": "JPEG",
                    "metadataLevel": "NONE",
                    "targetColorSpace": "SRGB",
                    "allowSilentQualityDegrade": false,
                    "jpegQuality": 85
                  }
                }
                """;

        mockMvc.perform(post("/api/imagebatch/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.jobId").exists())
                .andExpect(jsonPath("$.data.policyFingerprint").exists())
                .andExpect(jsonPath("$.data.totalItems").value(2));
    }

    @Test
    void testSubmit_Error_BudgetExceeded_TooManyItems() throws Exception {
        StringBuilder inputs = new StringBuilder("[");
        for (int i = 0; i < 150; i++) {
            if (i > 0) inputs.append(",");
            inputs.append(String.format("""
                    {"id": "%d", "storageRef": "s3://img-%d.jpg", "digest": "d-%d", "declaredWidth": 100, "declaredHeight": 100}
                    """, i, i, i));
        }
        inputs.append("]");

        String requestBody = String.format("""
                {
                  "inputs": %s,
                  "policy": {
                    "policyVersion": "1.0.0",
                    "outputFormat": "JPEG",
                    "metadataLevel": "NONE",
                    "targetColorSpace": "SRGB"
                  }
                }
                """, inputs.toString());

        mockMvc.perform(post("/api/imagebatch/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("ITEMS_OVERFLOW"))
                .andExpect(jsonPath("$.retryable").value(true));
    }

    @Test
    void testSubmit_Error_PolicyInvalid_InvalidCrop() throws Exception {
        String requestBody = """
                {
                  "inputs": [
                    {
                      "id": "0",
                      "storageRef": "s3://a.jpg",
                      "digest": "d-0",
                      "declaredWidth": 800,
                      "declaredHeight": 600
                    }
                  ],
                  "policy": {
                    "policyVersion": "1.0.0",
                    "resize": {
                      "cropX": 0,
                      "cropY": 0,
                      "cropWidth": 100
                    },
                    "outputFormat": "JPEG",
                    "metadataLevel": "NONE",
                    "targetColorSpace": "SRGB"
                  }
                }
                """;

        mockMvc.perform(post("/api/imagebatch/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("POLICY_INVALID"))
                .andExpect(jsonPath("$.retryable").value(false));
    }

    @Test
    void testGetProgress_Endpoint() throws Exception {
        String submitBody = """
                {
                  "inputs": [
                    {"id": "0", "storageRef": "s3://a.jpg", "digest": "d-0", "declaredWidth": 100, "declaredHeight": 100}
                  ],
                  "policy": {
                    "policyVersion": "1.0.0",
                    "outputFormat": "JPEG",
                    "metadataLevel": "NONE",
                    "targetColorSpace": "SRGB"
                  }
                }
                """;

        String submitResult = mockMvc.perform(post("/api/imagebatch/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(submitBody))
                .andReturn().getResponse().getContentAsString();

        JsonNode submitJson = objectMapper.readTree(submitResult);
        String jobId = submitJson.get("data").get("jobId").asText();

        mockMvc.perform(get("/api/imagebatch/progress/{jobId}", jobId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.jobId").value(jobId))
                .andExpect(jsonPath("$.data.status").exists())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.itemProgresses").isArray());
    }

    @Test
    void testGetBudget_Endpoint() throws Exception {
        mockMvc.perform(get("/api/imagebatch/budget"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.maxItemsPerJob").value(100))
                .andExpect(jsonPath("$.data.maxPixelsPerItem").value(33177600))
                .andExpect(jsonPath("$.data.maxTotalPixelsPerJob").value(500000000))
                .andExpect(jsonPath("$.data.maxWatermarkAssetBytes").value(524288))
                .andExpect(jsonPath("$.data.maxContainerProbeDepth").value(3))
                .andExpect(jsonPath("$.data.policyVersion").value("1.0.0"));
    }

    @Test
    void testResponseStructure_Success() throws Exception {
        String requestBody = """
                {
                  "inputs": [
                    {"id": "0", "storageRef": "s3://a.jpg", "digest": "d-0", "declaredWidth": 100, "declaredHeight": 100}
                  ],
                  "policy": {
                    "policyVersion": "1.0.0",
                    "outputFormat": "JPEG",
                    "metadataLevel": "NONE",
                    "targetColorSpace": "SRGB"
                  }
                }
                """;

        String resultStr = mockMvc.perform(post("/api/imagebatch/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn().getResponse().getContentAsString();

        JsonNode json = objectMapper.readTree(resultStr);

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("jobId"));
        assertTrue(data.has("policyFingerprint"));
        assertTrue(data.has("totalItems"));
    }

    @Test
    void testResponseStructure_Error() throws Exception {
        String requestBody = """
                {
                  "inputs": [],
                  "policy": {
                    "policyVersion": "1.0.0",
                    "outputFormat": "JPEG",
                    "metadataLevel": "NONE",
                    "targetColorSpace": "SRGB"
                  }
                }
                """;

        String resultStr = mockMvc.perform(post("/api/imagebatch/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn().getResponse().getContentAsString();

        JsonNode json = objectMapper.readTree(resultStr);

        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertFalse(json.get("success").asBoolean());
    }
}
