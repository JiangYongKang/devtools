package com.devtools.whooksig.test;

import com.devtools.whooksig.WHookSigConfig;
import com.devtools.whooksig.WHookSigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class WHookSigControllerContractTest {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final byte[] TEST_KEY = "my-webhook-secret-key-2025".getBytes(StandardCharsets.UTF_8);
    private static final String CONFIG_ID = "test-config-001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WHookSigService service;

    @BeforeEach
    void setUp() {
        service.unregisterConfig(CONFIG_ID);
        Map<String, byte[]> keys = new HashMap<>();
        keys.put("v1", TEST_KEY);
        WHookSigConfig config = WHookSigConfig.of(300, 300, 1048576, keys);
        service.registerConfig(CONFIG_ID, config);
    }

    @Test
    void testValidVerification() throws Exception {
        Instant now = Instant.now();
        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"payment.created\",\"id\":\"pay_123\",\"amount\":100.00}";

        String signature = computeSignature(TEST_KEY, timestampSeconds, body.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(post("/api/whooksig/verify/" + CONFIG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds))
                        .header(WHookSigConfig.SIGNATURE_HEADER, signature)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.matchedKeyVersion").value("v1"))
                .andExpect(jsonPath("$.data.bodyDigest").exists())
                .andExpect(jsonPath("$.errorCode").doesNotExist());
    }

    @Test
    void testTimestampExpired() throws Exception {
        Instant now = Instant.now();
        long timestampSeconds = now.getEpochSecond() - 700;
        String body = "{\"event\":\"test\"}";

        String signature = computeSignature(TEST_KEY, timestampSeconds, body.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(post("/api/whooksig/verify/" + CONFIG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds))
                        .header(WHookSigConfig.SIGNATURE_HEADER, signature)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TIMESTAMP_EXPIRED"));
    }

    @Test
    void testSignatureMismatch() throws Exception {
        Instant now = Instant.now();
        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"test\"}";

        String wrongSignature = "0000000000000000000000000000000000000000000000000000000000000000";

        mockMvc.perform(post("/api/whooksig/verify/" + CONFIG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds))
                        .header(WHookSigConfig.SIGNATURE_HEADER, wrongSignature)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("SIGNATURE_MISMATCH"));
    }

    @Test
    void testMissingTimestampHeader() throws Exception {
        String body = "{\"event\":\"test\"}";

        mockMvc.perform(post("/api/whooksig/verify/" + CONFIG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WHookSigConfig.SIGNATURE_HEADER, "abcdef")
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MISSING_TIMESTAMP"));
    }

    @Test
    void testMissingSignatureHeader() throws Exception {
        Instant now = Instant.now();
        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"test\"}";

        mockMvc.perform(post("/api/whooksig/verify/" + CONFIG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds))
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MISSING_SIGNATURE"));
    }

    @Test
    void testConfigNotFound() throws Exception {
        Instant now = Instant.now();
        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"test\"}";

        String signature = computeSignature(TEST_KEY, timestampSeconds, body.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(post("/api/whooksig/verify/non-existent-config")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds))
                        .header(WHookSigConfig.SIGNATURE_HEADER, signature)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CONFIG_NOT_FOUND"));
    }

    @Test
    void testResponseStructureValid() throws Exception {
        Instant now = Instant.now();
        long timestampSeconds = now.getEpochSecond();
        String body = "{\"event\":\"structure.test\",\"id\":456}";

        String signature = computeSignature(TEST_KEY, timestampSeconds, body.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(post("/api/whooksig/verify/" + CONFIG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(WHookSigConfig.TIMESTAMP_HEADER, Long.toString(timestampSeconds))
                        .header(WHookSigConfig.SIGNATURE_HEADER, signature)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").isBoolean())
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.data.valid").isBoolean())
                .andExpect(jsonPath("$.data.matchedKeyVersion").exists())
                .andExpect(jsonPath("$.data.bodyDigest").exists())
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andExpect(jsonPath("$.errorMessage").doesNotExist());
    }

    @Test
    void testResponseStructureError() throws Exception {
        mockMvc.perform(post("/api/whooksig/verify/" + CONFIG_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").isBoolean())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").exists())
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    private String computeSignature(byte[] key, long timestampSeconds, byte[] rawBody) throws Exception {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        SecretKeySpec secretKeySpec = new SecretKeySpec(key, HMAC_ALGORITHM);
        mac.init(secretKeySpec);

        String timestampStr = Long.toString(timestampSeconds);
        byte[] timestampBytes = timestampStr.getBytes(StandardCharsets.UTF_8);
        byte[] dotBytes = new byte[]{(byte) '.'};

        mac.update(timestampBytes);
        mac.update(dotBytes);
        if (rawBody != null && rawBody.length > 0) {
            mac.update(rawBody);
        }

        byte[] signatureBytes = mac.doFinal();
        return bytesToHex(signatureBytes);
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
