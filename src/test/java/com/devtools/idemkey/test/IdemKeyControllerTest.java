package com.devtools.idemkey.test;

import com.devtools.idemkey.IdemKeyApiRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class IdemKeyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testGenerateSuccess() throws Exception {
        IdemKeyApiRequest request = new IdemKeyApiRequest(
                List.of("order-123", "user-456"),
                null,
                "SHA256_HEX",
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/idemkey/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isString())
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        String key = json.get("data").asText();
        assertEquals(64, key.length());
        assertTrue(key.matches("^[a-f0-9]{64}$"));
    }

    @Test
    void testGenerateNullMaterials() throws Exception {
        IdemKeyApiRequest request = new IdemKeyApiRequest(
                null,
                null,
                "SHA256_HEX",
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/idemkey/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testGenerateInvalidAlgorithm() throws Exception {
        IdemKeyApiRequest request = new IdemKeyApiRequest(
                List.of("order-123"),
                null,
                "INVALID_ALGO",
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/idemkey/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_ALGORITHM"));
    }

    @Test
    void testCheckFirstAccepted() throws Exception {
        IdemKeyApiRequest request = new IdemKeyApiRequest(
                List.of("unique-order-789"),
                null,
                "SHA256_HEX",
                60L,
                10000
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/idemkey/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.state").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.idemKey").exists())
                .andExpect(jsonPath("$.data.firstSeenAt").exists());
    }

    @Test
    void testCheckDuplicate() throws Exception {
        IdemKeyApiRequest request = new IdemKeyApiRequest(
                List.of("unique-order-999"),
                null,
                "SHA256_HEX",
                60L,
                10000
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/idemkey/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("ACCEPTED"));

        mockMvc.perform(post("/api/idemkey/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.state").value("DUPLICATE"));
    }

    @Test
    void testCheckWithPreGeneratedKey() throws Exception {
        String validKey = "f".repeat(64);
        IdemKeyApiRequest request = new IdemKeyApiRequest(
                null,
                validKey,
                null,
                60L,
                10000
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/idemkey/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.state").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.idemKey").value(validKey));
    }

    @Test
    void testCheckWithInvalidKey() throws Exception {
        IdemKeyApiRequest request = new IdemKeyApiRequest(
                null,
                "invalid-key-format",
                null,
                60L,
                10000
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/idemkey/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_KEY"));
    }

    @Test
    void testCheckMissingBothKeyAndMaterials() throws Exception {
        IdemKeyApiRequest request = new IdemKeyApiRequest(
                null,
                null,
                null,
                60L,
                10000
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/idemkey/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testCheckWithUpperCaseKey() throws Exception {
        IdemKeyApiRequest request = new IdemKeyApiRequest(
                null,
                "A".repeat(64),
                null,
                60L,
                10000
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/idemkey/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_KEY"));
    }
}
