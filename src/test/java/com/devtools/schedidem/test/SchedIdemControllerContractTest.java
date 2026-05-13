package com.devtools.schedidem.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;

@SpringBootTest
@AutoConfigureMockMvc
class SchedIdemControllerContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testEvaluateSuccess() throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("triggerKey", "api-job-1");
        request.put("scheduleExpression", "0 12 * * ?");
        request.put("expressionVersion", "v1");
        request.put("idemSalt", "api-salt-1");
        request.put("windowSeconds", 60);
        request.put("missToleranceSeconds", 30);
        request.put("timezoneId", "UTC");

        mockMvc.perform(post("/api/schedidem/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.data.triggerKey").value("api-job-1"))
                .andExpect(jsonPath("$.data.scheduleExpression").value("0 12 * * ?"))
                .andExpect(jsonPath("$.data.triggerState").isNotEmpty())
                .andExpect(jsonPath("$.data.evaluatedAt").exists())
                .andExpect(jsonPath("$.data.shouldFire").isBoolean())
                .andExpect(jsonPath("$.data.isMissed").isBoolean())
                .andExpect(jsonPath("$.data.hasConflict").isBoolean())
                .andExpect(jsonPath("$.data.hintSummary").isNotEmpty());
    }

    @Test
    void testNullRequestReturnsError() throws Exception {
        mockMvc.perform(post("/api/schedidem/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testMissingTriggerKeyReturnsError() throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("scheduleExpression", "0 12 * * ?");

        mockMvc.perform(post("/api/schedidem/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testMissingScheduleExpressionReturnsError() throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("triggerKey", "job-without-schedule");

        mockMvc.perform(post("/api/schedidem/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testInvalidCronExpressionReturnsError() throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("triggerKey", "invalid-cron-job");
        request.put("scheduleExpression", "invalid expression");

        mockMvc.perform(post("/api/schedidem/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").exists());
    }

    @Test
    void testInvalidWindowSecondsReturnsError() throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("triggerKey", "invalid-window-job");
        request.put("scheduleExpression", "0 12 * * ?");
        request.put("windowSeconds", 100000);

        mockMvc.perform(post("/api/schedidem/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_WINDOW"));
    }

    @Test
    void testNegativeWindowSecondsReturnsError() throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("triggerKey", "negative-window-job");
        request.put("scheduleExpression", "0 12 * * ?");
        request.put("windowSeconds", -5);

        mockMvc.perform(post("/api/schedidem/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_WINDOW"));
    }

    @Test
    void testResponseStructureMatchesContract() throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("triggerKey", "contract-test-job");
        request.put("scheduleExpression", "0 * * * ?");
        request.put("expressionVersion", "contract-v1");
        request.put("idemSalt", "contract-salt");
        request.put("windowSeconds", 30);
        request.put("missToleranceSeconds", 10);

        mockMvc.perform(post("/api/schedidem/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").isBoolean())
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andExpect(jsonPath("$.errorMessage").doesNotExist())
                .andExpect(jsonPath("$.data.triggerKey").value("contract-test-job"))
                .andExpect(jsonPath("$.data.scheduleExpression").value("0 * * * ?"))
                .andExpect(jsonPath("$.data.expressionVersion").value("contract-v1"))
                .andExpect(jsonPath("$.data.idemSalt").value("contract-salt"))
                .andExpect(jsonPath("$.data.triggerState").exists())
                .andExpect(jsonPath("$.data.windowStart").exists())
                .andExpect(jsonPath("$.data.windowEnd").exists())
                .andExpect(jsonPath("$.data.targetFireTime").exists())
                .andExpect(jsonPath("$.data.history").isArray())
                .andExpect(jsonPath("$.data.hintSummary").exists());
    }

    @Test
    void testTriggerKeyTooLongReturnsError() throws Exception {
        StringBuilder longKey = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longKey.append("a");
        }

        Map<String, Object> request = new HashMap<>();
        request.put("triggerKey", longKey.toString());
        request.put("scheduleExpression", "0 12 * * ?");

        mockMvc.perform(post("/api/schedidem/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TRIGGER_KEY_TOO_LONG"));
    }

    @Test
    void testInvalidTimezoneReturnsError() throws Exception {
        Map<String, Object> request = new HashMap<>();
        request.put("triggerKey", "timezone-job");
        request.put("scheduleExpression", "0 12 * * ?");
        request.put("timezoneId", "Invalid/Timezone");

        mockMvc.perform(post("/api/schedidem/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_TIMEZONE"));
    }
}
