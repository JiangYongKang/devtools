package com.devtools.symcrypt.test;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class SymCryptControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testEncryptDecryptRoundTrip() throws Exception {
        String keyHex = "0123456789abcdef0123456789abcdef";
        String ivHex = "0123456789abcdef0123456789abcdef";
        String plaintext = "Test message for round trip";

        String encryptBody = String.format("""
                {
                    "plaintext": "%s",
                    "keyHex": "%s",
                    "ivHex": "%s",
                    "algorithm": "AES",
                    "mode": "CBC",
                    "padding": "PKCS5",
                    "encoding": "Base64"
                }
                """, plaintext, keyHex, ivHex);

        MvcResult encryptResult = mockMvc.perform(post("/api/symcrypt/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(encryptBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.output").exists())
                .andReturn();

        JsonNode encryptJson = objectMapper.readTree(encryptResult.getResponse().getContentAsString());
        String ciphertext = encryptJson.get("data").get("output").asText();

        String decryptBody = String.format("""
                {
                    "ciphertext": "%s",
                    "keyHex": "%s",
                    "ivHex": "%s",
                    "algorithm": "AES",
                    "mode": "CBC",
                    "padding": "PKCS5",
                    "encoding": "Base64"
                }
                """, ciphertext, keyHex, ivHex);

        mockMvc.perform(post("/api/symcrypt/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decryptBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.output").value(plaintext));
    }

    @Test
    void testEncryptInvalidKeyLengthError() throws Exception {
        String requestBody = """
                {
                    "plaintext": "test",
                    "keyHex": "01234567",
                    "ivHex": "0123456789abcdef0123456789abcdef",
                    "algorithm": "AES",
                    "mode": "CBC",
                    "padding": "PKCS5",
                    "encoding": "Base64"
                }
                """;

        mockMvc.perform(post("/api/symcrypt/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_KEY_LENGTH"));
    }

    @Test
    void testEncryptInvalidIvLengthError() throws Exception {
        String requestBody = """
                {
                    "plaintext": "test",
                    "keyHex": "0123456789abcdef0123456789abcdef",
                    "ivHex": "01234567",
                    "algorithm": "AES",
                    "mode": "CBC",
                    "padding": "PKCS5",
                    "encoding": "Base64"
                }
                """;

        mockMvc.perform(post("/api/symcrypt/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_IV_LENGTH"));
    }

    @Test
    void testDecryptWithWrongKeyFails() throws Exception {
        String keyHex = "0123456789abcdef0123456789abcdef";
        String wrongKeyHex = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String ivHex = "0123456789abcdef0123456789abcdef";

        String encryptBody = String.format("""
                {
                    "plaintext": "secret message",
                    "keyHex": "%s",
                    "ivHex": "%s"
                }
                """, keyHex, ivHex);

        MvcResult encryptResult = mockMvc.perform(post("/api/symcrypt/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(encryptBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode encryptJson = objectMapper.readTree(encryptResult.getResponse().getContentAsString());
        String ciphertext = encryptJson.get("data").get("output").asText();

        String decryptBody = String.format("""
                {
                    "ciphertext": "%s",
                    "keyHex": "%s",
                    "ivHex": "%s"
                }
                """, ciphertext, wrongKeyHex, ivHex);

        mockMvc.perform(post("/api/symcrypt/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decryptBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("DECRYPT_FAILED"));
    }

    @Test
    void testEmptyPlaintextError() throws Exception {
        String requestBody = """
                {
                    "plaintext": "",
                    "keyHex": "0123456789abcdef0123456789abcdef",
                    "ivHex": "0123456789abcdef0123456789abcdef"
                }
                """;

        mockMvc.perform(post("/api/symcrypt/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_INPUT"));
    }

    @Test
    void testNullKeyError() throws Exception {
        String requestBody = """
                {
                    "plaintext": "test",
                    "keyHex": null,
                    "ivHex": "0123456789abcdef0123456789abcdef"
                }
                """;

        mockMvc.perform(post("/api/symcrypt/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testInvalidHexKeyError() throws Exception {
        String requestBody = """
                {
                    "plaintext": "test",
                    "keyHex": "zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz",
                    "ivHex": "0123456789abcdef0123456789abcdef"
                }
                """;

        mockMvc.perform(post("/api/symcrypt/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_HEX"));
    }

    @Test
    void testHexEncodingRoundTrip() throws Exception {
        String requestBody = """
                {
                    "plaintext": "test hex encoding",
                    "keyHex": "0123456789abcdef0123456789abcdef",
                    "ivHex": "0123456789abcdef0123456789abcdef",
                    "algorithm": "AES",
                    "mode": "CBC",
                    "padding": "PKCS5",
                    "encoding": "Hex"
                }
                """;

        MvcResult encryptResult = mockMvc.perform(post("/api/symcrypt/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode encryptJson = objectMapper.readTree(encryptResult.getResponse().getContentAsString());
        String ciphertext = encryptJson.get("data").get("output").asText();
        assertTrue(ciphertext.matches("[0-9a-f]+"));

        String decryptBody = String.format("""
                {
                    "ciphertext": "%s",
                    "keyHex": "0123456789abcdef0123456789abcdef",
                    "ivHex": "0123456789abcdef0123456789abcdef",
                    "algorithm": "AES",
                    "mode": "CBC",
                    "padding": "PKCS5",
                    "encoding": "Hex"
                }
                """, ciphertext);

        mockMvc.perform(post("/api/symcrypt/decrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(decryptBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.output").value("test hex encoding"));
    }

    @Test
    void testResponseStructureSuccess() throws Exception {
        String requestBody = """
                {
                    "plaintext": "structure test",
                    "keyHex": "0123456789abcdef0123456789abcdef",
                    "ivHex": "0123456789abcdef0123456789abcdef"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/symcrypt/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());

        JsonNode data = json.get("data");
        assertTrue(data.has("output"));
        assertTrue(data.has("algorithm"));
        assertTrue(data.has("mode"));
        assertTrue(data.has("padding"));
        assertTrue(data.has("encoding"));
    }

    @Test
    void testResponseStructureError() throws Exception {
        String requestBody = """
                {
                    "plaintext": ""
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/symcrypt/encrypt")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
        assertFalse(json.get("success").asBoolean());
        assertNotNull(json.get("errorCode").asText());
    }
}
