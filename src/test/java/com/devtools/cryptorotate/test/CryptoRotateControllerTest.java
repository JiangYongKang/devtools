package com.devtools.cryptorotate.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.devtools.cryptorotate.*;

import java.util.List;

@SpringBootTest
@AutoConfigureMockMvc
class CryptoRotateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testGenerateAesKeySuccess() throws Exception {
        List<CryptoRotateApiRequest.KeyRequestItem> items = List.of(
                new CryptoRotateApiRequest.KeyRequestItem(
                        "AES", 256, null, "RAW_BASE64", "key-api-aes-001", "AES-256 API test"
                )
        );
        CryptoRotateApiRequest request = new CryptoRotateApiRequest("v1.0", items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(1))
                .andExpect(jsonPath("$.data.successCount").value(1))
                .andExpect(jsonPath("$.data.items[0].success").value(true))
                .andExpect(jsonPath("$.data.items[0].keyId").value("key-api-aes-001"))
                .andExpect(jsonPath("$.data.items[0].family").value("AES"))
                .andExpect(jsonPath("$.data.items[0].keySize").value(256))
                .andExpect(jsonPath("$.data.items[0].parameterDigest").exists())
                .andExpect(jsonPath("$.data.items[0].privateKeyMaterial").exists())
                .andExpect(jsonPath("$.data.items[0].sensitiveMaterialInResponse").value(true));
    }

    @Test
    void testGenerateRsaKeyPairWithDeprecationWarning() throws Exception {
        List<CryptoRotateApiRequest.KeyRequestItem> items = List.of(
                new CryptoRotateApiRequest.KeyRequestItem(
                        "RSA", 2048, null, "PEM", "key-api-rsa-dep", "RSA-2048 deprecated"
                )
        );
        CryptoRotateApiRequest request = new CryptoRotateApiRequest("v1.0", items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[0].hasDeprecationWarning").value(true))
                .andExpect(jsonPath("$.data.items[0].deprecationLevel").value("WARNING"))
                .andExpect(jsonPath("$.data.items[0].recommendedRotationDays").exists())
                .andExpect(jsonPath("$.data.items[0].publicKeyMaterial").exists())
                .andExpect(jsonPath("$.data.items[0].privateKeyMaterial").exists());
    }

    @Test
    void testGenerateWithInvalidKeySizeReturnsError() throws Exception {
        List<CryptoRotateApiRequest.KeyRequestItem> items = List.of(
                new CryptoRotateApiRequest.KeyRequestItem(
                        "AES", 512, null, "PEM", "key-bad-size", "Invalid AES size"
                )
        );
        CryptoRotateApiRequest request = new CryptoRotateApiRequest("v1.0", items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.items[0].success").value(false))
                .andExpect(jsonPath("$.data.items[0].errorCode").value("INVALID_KEY_SIZE"));
    }

    @Test
    void testGenerateWithBatchSizeExceeded() throws Exception {
        List<CryptoRotateApiRequest.KeyRequestItem> items = new java.util.ArrayList<>();
        for (int i = 0; i <= CryptoRotateService.getMaxBatchSize(); i++) {
            items.add(new CryptoRotateApiRequest.KeyRequestItem(
                    "AES", 256, null, "RAW_BASE64", "key-" + i, null
            ));
        }
        CryptoRotateApiRequest request = new CryptoRotateApiRequest("v1.0", items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_SIZE_EXCEEDED"));
    }

    @Test
    void testGenerateWithEmptyItems() throws Exception {
        CryptoRotateApiRequest request = new CryptoRotateApiRequest("v1.0", List.of());
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testGenerateWithNullBody() throws Exception {
        mockMvc.perform(post("/api/cryptorotate/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testGenerateWithInvalidFamily() throws Exception {
        List<CryptoRotateApiRequest.KeyRequestItem> items = List.of(
                new CryptoRotateApiRequest.KeyRequestItem(
                        "UNKNOWN_ALGO", 256, null, "PEM", "key-bad-algo", null
                )
        );
        CryptoRotateApiRequest request = new CryptoRotateApiRequest("v1.0", items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_FAMILY"));
    }

    @Test
    void testHintEndpointForRsa2048() throws Exception {
        CryptoRotateController.RotationHintApiRequest request =
                new CryptoRotateController.RotationHintApiRequest("RSA", 2048, null, null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/hint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.family").value("RSA"))
                .andExpect(jsonPath("$.data.keySize").value(2048))
                .andExpect(jsonPath("$.data.deprecationLevel").value("WARNING"))
                .andExpect(jsonPath("$.data.recommendedRotationDays").exists())
                .andExpect(jsonPath("$.data.recommendedRotateBy").exists());
    }

    @Test
    void testHintEndpointForAes256() throws Exception {
        CryptoRotateController.RotationHintApiRequest request =
                new CryptoRotateController.RotationHintApiRequest("AES", 256, null, null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/hint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deprecationLevel").value("NONE"));
    }

    @Test
    void testHintEndpointWithInvalidDate() throws Exception {
        CryptoRotateController.RotationHintApiRequest request =
                new CryptoRotateController.RotationHintApiRequest("AES", 256, null, "invalid-date");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/hint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_DATE"));
    }

    @Test
    void testHintEndpointWithMissingFamily() throws Exception {
        CryptoRotateController.RotationHintApiRequest request =
                new CryptoRotateController.RotationHintApiRequest(null, 256, null, null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/hint")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testResponseStructureValidation() throws Exception {
        List<CryptoRotateApiRequest.KeyRequestItem> items = List.of(
                new CryptoRotateApiRequest.KeyRequestItem(
                        "RSA", 3072, null, "PEM", "key-struct-test", "Structure test"
                )
        );
        CryptoRotateApiRequest request = new CryptoRotateApiRequest("v1.0", items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/cryptorotate/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.templateVersion").value("v1.0"))
                .andExpect(jsonPath("$.data.batchDigest").exists())
                .andExpect(jsonPath("$.data.items[0].publicKeyFingerprint").exists())
                .andExpect(jsonPath("$.data.items[0].parameterDigest").exists())
                .andExpect(jsonPath("$.data.items[0].format").value("PEM"))
                .andExpect(jsonPath("$.data.items[0].hasDeprecationWarning").value(false))
                .andExpect(jsonPath("$.data.items[0].deprecationLevel").value("NONE"))
                .andExpect(jsonPath("$.data.items[0].recommendedRotationDays").exists())
                .andExpect(jsonPath("$.data.items[0].recommendedRotateBy").exists());
    }
}
