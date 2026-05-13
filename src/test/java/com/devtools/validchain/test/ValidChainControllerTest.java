package com.devtools.validchain.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.devtools.validchain.*;

import java.util.*;

@SpringBootTest
@AutoConfigureMockMvc
class ValidChainControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ValidChainService validChainService;

    private static final String SNAPSHOT_ID = "user_registration";
    private static final String VERSION = "v1";

    @BeforeEach
    void setUp() {
        List<RuleDefinition> rules = new ArrayList<>();
        rules.add(new RuleDefinition("username_not_blank", RuleType.FIELD, "username",
                List.of(), "FIELD_NOT_BLANK", "validchain.not_blank", Map.of(), 1, true));
        rules.add(new RuleDefinition("username_min_length", RuleType.FIELD, "username",
                List.of(), "FIELD_MIN_LENGTH", "validchain.min_length", Map.of("min", "3"), 2, false));
        rules.add(new RuleDefinition("email_not_null", RuleType.FIELD, "email",
                List.of(), "FIELD_NOT_NULL", "validchain.not_null", Map.of(), 1, false));
        rules.add(new RuleDefinition("email_format", RuleType.FIELD, "email",
                List.of(), "FIELD_EMAIL", "validchain.email_format", Map.of(), 2, false));
        rules.add(new RuleDefinition("password_not_blank", RuleType.FIELD, "password",
                List.of(), "FIELD_NOT_BLANK", "validchain.not_blank", Map.of(), 1, false));
        rules.add(new RuleDefinition("password_match", RuleType.CROSS_FIELD, "password",
                List.of("confirmPassword"), "CROSS_PASSWORD_MATCH", "validchain.password_match",
                Map.of(), 10, false));

        validChainService.loadSnapshot(new RuleSnapshot(SNAPSHOT_ID, VERSION, rules));
    }

    @Test
    void testValidateSuccess() throws Exception {
        Map<String, Object> fieldValues = new HashMap<>();
        fieldValues.put("username", "john_doe");
        fieldValues.put("email", "john@example.com");
        fieldValues.put("password", "secret");
        fieldValues.put("confirmPassword", "secret");

        ValidateApiRequest request = new ValidateApiRequest(SNAPSHOT_ID, VERSION, "zh-CN", fieldValues, null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/validchain/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.valid").value(true))
                .andExpect(jsonPath("$.data.totalRulesEvaluated").value(6))
                .andExpect(jsonPath("$.data.violations").isArray())
                .andExpect(jsonPath("$.data.violations.length()").value(0));
    }

    @Test
    void testValidateWithViolations() throws Exception {
        Map<String, Object> fieldValues = new HashMap<>();
        fieldValues.put("username", "");
        fieldValues.put("email", "invalid-email");
        fieldValues.put("password", "secret");
        fieldValues.put("confirmPassword", "different");

        ValidateApiRequest request = new ValidateApiRequest(SNAPSHOT_ID, VERSION, "zh-CN", fieldValues, null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/validchain/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.valid").value(false))
                .andExpect(jsonPath("$.data.violations.length()").value(3))
                .andExpect(jsonPath("$.data.violations[0].errorCode").value("FIELD_NOT_BLANK"))
                .andExpect(jsonPath("$.data.violations[0].fieldName").value("username"));
    }

    @Test
    void testValidateWithNullRequest() throws Exception {
        mockMvc.perform(post("/api/validchain/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("SNAPSHOT_REQUIRED"));
    }

    @Test
    void testValidateWithMissingSnapshotId() throws Exception {
        Map<String, Object> fieldValues = Map.of("username", "test");
        ValidateApiRequest request = new ValidateApiRequest(null, VERSION, "zh-CN", fieldValues, null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/validchain/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("SNAPSHOT_REQUIRED"));
    }

    @Test
    void testValidateBatchSuccess() throws Exception {
        List<Map<String, Object>> batch = new ArrayList<>();

        Map<String, Object> item1 = new HashMap<>();
        item1.put("username", "user1");
        item1.put("email", "user1@example.com");
        item1.put("password", "pass1");
        item1.put("confirmPassword", "pass1");

        Map<String, Object> item2 = new HashMap<>();
        item2.put("username", "user2");
        item2.put("email", "user2@example.com");
        item2.put("password", "pass2");
        item2.put("confirmPassword", "pass2");

        batch.add(item1);
        batch.add(item2);

        ValidateApiRequest request = new ValidateApiRequest(SNAPSHOT_ID, VERSION, "zh-CN", null, batch);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/validchain/validate/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].valid").value(true))
                .andExpect(jsonPath("$.data[1].valid").value(true));
    }

    @Test
    void testValidateBatchWithMixedResults() throws Exception {
        List<Map<String, Object>> batch = new ArrayList<>();

        Map<String, Object> item1 = new HashMap<>();
        item1.put("username", "valid_user");
        item1.put("email", "valid@example.com");
        item1.put("password", "pass");
        item1.put("confirmPassword", "pass");

        Map<String, Object> item2 = new HashMap<>();
        item2.put("username", "");
        item2.put("email", "invalid");
        item2.put("password", "pass");
        item2.put("confirmPassword", "mismatch");

        batch.add(item1);
        batch.add(item2);

        ValidateApiRequest request = new ValidateApiRequest(SNAPSHOT_ID, VERSION, "zh-CN", null, batch);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/validchain/validate/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].valid").value(true))
                .andExpect(jsonPath("$.data[1].valid").value(false));
    }

    @Test
    void testValidateBatchSizeExceeded() throws Exception {
        List<Map<String, Object>> batch = new ArrayList<>();
        for (int i = 0; i <= ValidChainService.getMaxBatchSize(); i++) {
            Map<String, Object> item = new HashMap<>();
            item.put("username", "user" + i);
            item.put("email", "user" + i + "@example.com");
            item.put("password", "pass");
            item.put("confirmPassword", "pass");
            batch.add(item);
        }

        ValidateApiRequest request = new ValidateApiRequest(SNAPSHOT_ID, VERSION, "zh-CN", null, batch);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/validchain/validate/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_SIZE_EXCEEDED"));
    }

    @Test
    void testValidateResponseStructure() throws Exception {
        Map<String, Object> fieldValues = new HashMap<>();
        fieldValues.put("username", "test_user");
        fieldValues.put("email", "test@example.com");
        fieldValues.put("password", "secret");
        fieldValues.put("confirmPassword", "secret");

        ValidateApiRequest request = new ValidateApiRequest(SNAPSHOT_ID, VERSION, "zh-CN", fieldValues, null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/validchain/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalRulesEvaluated").value(6))
                .andExpect(jsonPath("$.data.shortCircuited").value(0))
                .andExpect(jsonPath("$.data.violations").isArray());
    }
}
