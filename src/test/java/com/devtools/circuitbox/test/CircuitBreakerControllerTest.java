package com.devtools.circuitbox.test;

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
class CircuitBreakerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testCreateCircuitBreakerSuccess() throws Exception {
        String requestBody = "{" +
                "\"key\": \"api-contract-test\"," +
                "\"failureType\": \"CONSECUTIVE_FAILURES\"," +
                "\"windowSize\": 10," +
                "\"consecutiveFailureThreshold\": 3," +
                "\"halfOpenPermittedCount\": 2," +
                "\"waitDurationInOpenStateMs\": 1000" +
                "}";

        mockMvc.perform(post("/api/circuit-breaker/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.key").value("api-contract-test"))
                .andExpect(jsonPath("$.data.failureType").value("CONSECUTIVE_FAILURES"))
                .andExpect(jsonPath("$.data.state").value("CLOSED"))
                .andExpect(jsonPath("$.data.permitted").value(false));
    }

    @Test
    void testCreateCircuitBreakerInvalidKey() throws Exception {
        String requestBody = "{" +
                "\"key\": \"\"," +
                "\"failureType\": \"CONSECUTIVE_FAILURES\"," +
                "\"windowSize\": 10," +
                "\"consecutiveFailureThreshold\": 3," +
                "\"halfOpenPermittedCount\": 2," +
                "\"waitDurationInOpenStateMs\": 1000" +
                "}";

        mockMvc.perform(post("/api/circuit-breaker/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_KEY"));
    }

    @Test
    void testCreateCircuitBreakerInvalidHalfOpenCount() throws Exception {
        String requestBody = "{" +
                "\"key\": \"invalid-count\"," +
                "\"failureType\": \"CONSECUTIVE_FAILURES\"," +
                "\"windowSize\": 10," +
                "\"consecutiveFailureThreshold\": 3," +
                "\"halfOpenPermittedCount\": 0," +
                "\"waitDurationInOpenStateMs\": 1000" +
                "}";

        mockMvc.perform(post("/api/circuit-breaker/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_HALF_OPEN_COUNT"));
    }

    @Test
    void testAcquireThenFailureThenOpenReject() throws Exception {
        String createBody = "{" +
                "\"key\": \"acquire-fail-test\"," +
                "\"failureType\": \"CONSECUTIVE_FAILURES\"," +
                "\"windowSize\": 10," +
                "\"consecutiveFailureThreshold\": 2," +
                "\"halfOpenPermittedCount\": 1," +
                "\"waitDurationInOpenStateMs\": 60000" +
                "}";

        mockMvc.perform(post("/api/circuit-breaker/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/circuit-breaker/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"acquire-fail-test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.state").value("CLOSED"))
                .andExpect(jsonPath("$.data.permitted").value(true));

        mockMvc.perform(post("/api/circuit-breaker/failure")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"acquire-fail-test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/circuit-breaker/failure")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"acquire-fail-test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.stateChanged").value(true));

        mockMvc.perform(post("/api/circuit-breaker/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"acquire-fail-test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.state").value("OPEN"))
                .andExpect(jsonPath("$.data.permitted").value(false));
    }

    @Test
    void testHalfOpenRecoverySuccess() throws Exception {
        String createBody = "{" +
                "\"key\": \"half-open-recovery\"," +
                "\"failureType\": \"CONSECUTIVE_FAILURES\"," +
                "\"windowSize\": 10," +
                "\"consecutiveFailureThreshold\": 1," +
                "\"halfOpenPermittedCount\": 1," +
                "\"waitDurationInOpenStateMs\": 1" +
                "}";

        mockMvc.perform(post("/api/circuit-breaker/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/circuit-breaker/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"half-open-recovery\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/circuit-breaker/failure")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"half-open-recovery\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("OPEN"));

        Thread.sleep(10);

        mockMvc.perform(post("/api/circuit-breaker/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"half-open-recovery\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("HALF_OPEN"))
                .andExpect(jsonPath("$.data.permitted").value(true));

        mockMvc.perform(post("/api/circuit-breaker/success")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"half-open-recovery\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("CLOSED"))
                .andExpect(jsonPath("$.data.stateChanged").value(true));
    }

    @Test
    void testResetCircuitBreaker() throws Exception {
        String createBody = "{" +
                "\"key\": \"reset-test\"," +
                "\"failureType\": \"CONSECUTIVE_FAILURES\"," +
                "\"windowSize\": 10," +
                "\"consecutiveFailureThreshold\": 1," +
                "\"halfOpenPermittedCount\": 1," +
                "\"waitDurationInOpenStateMs\": 60000" +
                "}";

        mockMvc.perform(post("/api/circuit-breaker/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/circuit-breaker/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"reset-test\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/circuit-breaker/failure")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"reset-test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("OPEN"));

        mockMvc.perform(post("/api/circuit-breaker/reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"reset-test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("CLOSED"));

        mockMvc.perform(post("/api/circuit-breaker/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"reset-test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.state").value("CLOSED"))
                .andExpect(jsonPath("$.data.permitted").value(true));
    }

    @Test
    void testAcquireUnknownKey() throws Exception {
        mockMvc.perform(post("/api/circuit-breaker/acquire")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\": \"unknown-key-12345\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_KEY"));
    }

    @Test
    void testInvalidFailureRateConfig() throws Exception {
        String requestBody = "{" +
                "\"key\": \"invalid-rate\"," +
                "\"failureType\": \"FAILURE_RATE\"," +
                "\"windowSize\": 10," +
                "\"failureRateThreshold\": 2.0," +
                "\"halfOpenPermittedCount\": 1," +
                "\"waitDurationInOpenStateMs\": 1000" +
                "}";

        mockMvc.perform(post("/api/circuit-breaker/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_FAILURE_RATE"));
    }
}
