package com.devtools.backoff.test;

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
class BackoffControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testGenerateSuccessNoJitter() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 100," +
                "\"multiplier\": 2," +
                "\"maxDelay\": 800," +
                "\"maxSteps\": 4," +
                "\"timeUnit\": \"MILLISECONDS\"," +
                "\"jitterType\": \"NONE\"" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.initialDelay").value(100))
                .andExpect(jsonPath("$.data.multiplier").value(2))
                .andExpect(jsonPath("$.data.maxDelay").value(800))
                .andExpect(jsonPath("$.data.maxSteps").value(4))
                .andExpect(jsonPath("$.data.timeUnit").value("MILLISECONDS"))
                .andExpect(jsonPath("$.data.jitterType").value("NONE"))
                .andExpect(jsonPath("$.data.intervals", hasSize(4)))
                .andExpect(jsonPath("$.data.intervals[0]").value(100))
                .andExpect(jsonPath("$.data.intervals[1]").value(200))
                .andExpect(jsonPath("$.data.intervals[2]").value(400))
                .andExpect(jsonPath("$.data.intervals[3]").value(800))
                .andExpect(jsonPath("$.data.truncated").value(true));
    }

    @Test
    void testGenerateSuccessWithCapTruncation() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 100," +
                "\"multiplier\": 2," +
                "\"maxDelay\": 500," +
                "\"maxSteps\": 5," +
                "\"jitterType\": \"NONE\"" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.intervals", hasSize(4)))
                .andExpect(jsonPath("$.data.truncated").value(true));
    }

    @Test
    void testGenerateSuccessWithFixedJitter() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 100," +
                "\"multiplier\": 2," +
                "\"maxDelay\": 800," +
                "\"maxSteps\": 4," +
                "\"jitterType\": \"FIXED\"," +
                "\"jitterMagnitude\": 0.5," +
                "\"jitterSeed\": 42" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.jitterType").value("FIXED"))
                .andExpect(jsonPath("$.data.jitterMagnitude").value(0.5))
                .andExpect(jsonPath("$.data.jitterSeed").value(42))
                .andExpect(jsonPath("$.data.intervals", hasSize(4)));
    }

    @Test
    void testGenerateSuccessWithFullJitter() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 100," +
                "\"multiplier\": 2," +
                "\"maxDelay\": 800," +
                "\"maxSteps\": 4," +
                "\"jitterType\": \"FULL\"," +
                "\"jitterMagnitude\": 0.5," +
                "\"jitterSeed\": 42" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.jitterType").value("FULL"))
                .andExpect(jsonPath("$.data.intervals", hasSize(4)));
    }

    @Test
    void testGenerateSuccessWithNanoseconds() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 1000000," +
                "\"multiplier\": 3," +
                "\"maxDelay\": 10000000," +
                "\"maxSteps\": 4," +
                "\"timeUnit\": \"NANOSECONDS\"," +
                "\"jitterType\": \"NONE\"" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.timeUnit").value("NANOSECONDS"))
                .andExpect(jsonPath("$.data.intervals", hasSize(4)))
                .andExpect(jsonPath("$.data.intervals[0]").value(1000000))
                .andExpect(jsonPath("$.data.intervals[1]").value(3000000))
                .andExpect(jsonPath("$.data.intervals[2]").value(9000000))
                .andExpect(jsonPath("$.data.intervals[3]").value(10000000))
                .andExpect(jsonPath("$.data.truncated").value(true));
    }

    @Test
    void testGenerateErrorNullInitialDelay() throws Exception {
        String requestBody = "{" +
                "\"multiplier\": 2," +
                "\"maxDelay\": 500," +
                "\"maxSteps\": 5," +
                "\"jitterType\": \"NONE\"" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testGenerateErrorInvalidMultiplier() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 100," +
                "\"multiplier\": 0," +
                "\"maxDelay\": 500," +
                "\"maxSteps\": 5," +
                "\"jitterType\": \"NONE\"" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_MULTIPLIER"));
    }

    @Test
    void testGenerateErrorInvalidMaxDelay() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 100," +
                "\"multiplier\": 2," +
                "\"maxDelay\": -100," +
                "\"maxSteps\": 5," +
                "\"jitterType\": \"NONE\"" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_MAX_DELAY"));
    }

    @Test
    void testGenerateErrorMaxStepsExceedsLimit() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 100," +
                "\"multiplier\": 2," +
                "\"maxDelay\": 1000," +
                "\"maxSteps\": 101," +
                "\"jitterType\": \"NONE\"" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_MAX_STEPS"));
    }

    @Test
    void testGenerateErrorInitialDelayExceedsMax() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 1000000001," +
                "\"multiplier\": 2," +
                "\"maxDelay\": 5000000000," +
                "\"maxSteps\": 5," +
                "\"jitterType\": \"NONE\"" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_INITIAL_DELAY"));
    }

    @Test
    void testGenerateErrorOverflow() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 1000000000," +
                "\"multiplier\": 10," +
                "\"maxSteps\": 20," +
                "\"jitterType\": \"NONE\"" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MULTIPLICATION_OVERFLOW"));
    }

    @Test
    void testGenerateErrorInvalidJitterMagnitude() throws Exception {
        String requestBody = "{" +
                "\"initialDelay\": 100," +
                "\"multiplier\": 2," +
                "\"maxDelay\": 500," +
                "\"maxSteps\": 5," +
                "\"jitterType\": \"FIXED\"," +
                "\"jitterMagnitude\": 1.5" +
                "}";

        mockMvc.perform(post("/api/backoff/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_JITTER_MAGNITUDE"));
    }
}
