package com.devtools.ratelimit.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class RateLimitControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testAcquireSuccess() throws Exception {
        String requestBody = "{" +
                "\"identifier\": \"user-api-123\"," +
                "\"algorithm\": \"SLIDING_WINDOW\"," +
                "\"windowSizeSeconds\": 60," +
                "\"limitPerWindow\": 100," +
                "\"burstCapacity\": 10," +
                "\"requestCount\": 1" +
                "}";

        mockMvc.perform(post("/api/ratelimit/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.identifier").value("user-api-123"))
                .andExpect(jsonPath("$.data.allowed").value(true))
                .andExpect(jsonPath("$.data.remainingLimit").value(99))
                .andExpect(jsonPath("$.data.windowSizeSeconds").value(60))
                .andExpect(jsonPath("$.data.limitPerWindow").value(100))
                .andExpect(jsonPath("$.data.usedInWindow").value(1))
                .andExpect(jsonPath("$.data.burstRemaining").value(9));
    }

    @Test
    void testAcquireRateLimited() throws Exception {
        String baseRequestBody = "{" +
                "\"identifier\": \"user-limited-456\"," +
                "\"algorithm\": \"SLIDING_WINDOW\"," +
                "\"windowSizeSeconds\": 60," +
                "\"limitPerWindow\": 3," +
                "\"burstCapacity\": 3," +
                "\"requestCount\": 1" +
                "}";

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/ratelimit/acquire")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(baseRequestBody))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data.allowed").value(true));
        }

        mockMvc.perform(post("/api/ratelimit/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content(baseRequestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allowed").value(false));
    }

    @Test
    void testAcquireInvalidWindowSize() throws Exception {
        String requestBody = "{" +
                "\"identifier\": \"user-789\"," +
                "\"algorithm\": \"SLIDING_WINDOW\"," +
                "\"windowSizeSeconds\": -1," +
                "\"limitPerWindow\": 100," +
                "\"burstCapacity\": 10," +
                "\"requestCount\": 1" +
                "}";

        mockMvc.perform(post("/api/ratelimit/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_WINDOW_SIZE"));
    }

    @Test
    void testAcquireInvalidIdentifier() throws Exception {
        String requestBody = "{" +
                "\"identifier\": \"user@invalid\"," +
                "\"algorithm\": \"SLIDING_WINDOW\"," +
                "\"windowSizeSeconds\": 60," +
                "\"limitPerWindow\": 100," +
                "\"burstCapacity\": 10," +
                "\"requestCount\": 1" +
                "}";

        mockMvc.perform(post("/api/ratelimit/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_IDENTIFIER"));
    }

    @Test
    void testBatchSuccess() throws Exception {
        String requestBody = "{" +
                "\"requests\": [" +
                "  {" +
                "    \"identifier\": \"user-batch-1\"," +
                "    \"algorithm\": \"SLIDING_WINDOW\"," +
                "    \"windowSizeSeconds\": 60," +
                "    \"limitPerWindow\": 100," +
                "    \"burstCapacity\": 10," +
                "    \"requestCount\": 1" +
                "  }," +
                "  {" +
                "    \"identifier\": \"user-batch-2\"," +
                "    \"algorithm\": \"SLIDING_WINDOW\"," +
                "    \"windowSizeSeconds\": 60," +
                "    \"limitPerWindow\": 50," +
                "    \"burstCapacity\": 20," +
                "    \"requestCount\": 2" +
                "  }" +
                "]" +
                "}";

        mockMvc.perform(post("/api/ratelimit/batch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.results", hasSize(2)))
                .andExpect(jsonPath("$.data.results[0].identifier").value("user-batch-1"))
                .andExpect(jsonPath("$.data.results[0].allowed").value(true))
                .andExpect(jsonPath("$.data.results[0].remainingLimit").value(99))
                .andExpect(jsonPath("$.data.results[1].identifier").value("user-batch-2"))
                .andExpect(jsonPath("$.data.results[1].allowed").value(true))
                .andExpect(jsonPath("$.data.results[1].remainingLimit").value(48));
    }

    @Test
    void testBatchWithRateLimit() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/ratelimit/acquire")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{" +
                            "\"identifier\": \"user-batch-limited\"," +
                            "\"algorithm\": \"SLIDING_WINDOW\"," +
                            "\"windowSizeSeconds\": 60," +
                            "\"limitPerWindow\": 5," +
                            "\"burstCapacity\": 5," +
                            "\"requestCount\": 1" +
                            "}"))
                    .andExpect(jsonPath("$.success").value(true));
        }

        String requestBody = "{" +
                "\"requests\": [" +
                "  {" +
                "    \"identifier\": \"user-batch-limited\"," +
                "    \"algorithm\": \"SLIDING_WINDOW\"," +
                "    \"windowSizeSeconds\": 60," +
                "    \"limitPerWindow\": 5," +
                "    \"burstCapacity\": 5," +
                "    \"requestCount\": 1" +
                "  }" +
                "]" +
                "}";

        mockMvc.perform(post("/api/ratelimit/batch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.results[0].allowed").value(false));
    }
}
