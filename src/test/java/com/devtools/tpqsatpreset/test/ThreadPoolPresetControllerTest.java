package com.devtools.tpqsatpreset.test;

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
class ThreadPoolPresetControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testSubmitSyncSuccess() throws Exception {
        String requestBody = "{" +
                "\"presetName\": \"BATCH_PROCESSING\"," +
                "\"timeoutMs\": 1000" +
                "}";

        mockMvc.perform(post("/api/threadpool-preset/submit/sync")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(true));
    }

    @Test
    void testSubmitAsyncSuccess() throws Exception {
        String requestBody = "{" +
                "\"presetName\": \"EVENT_BACKFILL\"," +
                "\"timeoutMs\": 1000" +
                "}";

        mockMvc.perform(post("/api/threadpool-preset/submit/async")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(true));
    }

    @Test
    void testGetHealthSuccess() throws Exception {
        mockMvc.perform(get("/api/threadpool-preset/health")
                .param("presetName", "BATCH_PROCESSING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.presetName").value("BATCH_PROCESSING"))
                .andExpect(jsonPath("$.data.corePoolSize").value(2))
                .andExpect(jsonPath("$.data.maxPoolSize").value(4))
                .andExpect(jsonPath("$.data.shutdown").value(false));
    }

    @Test
    void testInvalidPresetNameError() throws Exception {
        String requestBody = "{" +
                "\"presetName\": \"INVALID_PRESET\"," +
                "\"timeoutMs\": 1000" +
                "}";

        mockMvc.perform(post("/api/threadpool-preset/submit/sync")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PRESET"));
    }

    @Test
    void testNullPresetNameError() throws Exception {
        String requestBody = "{" +
                "\"timeoutMs\": 1000" +
                "}";

        mockMvc.perform(post("/api/threadpool-preset/submit/sync")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testResetMetricsSuccess() throws Exception {
        mockMvc.perform(post("/api/threadpool-preset/metrics/reset")
                .param("presetName", "EVENT_BACKFILL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testShutdownPoolThenSubmit() throws Exception {
        mockMvc.perform(post("/api/threadpool-preset/shutdown")
                .param("presetName", "ASYNC_GATEWAY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        String requestBody = "{" +
                "\"presetName\": \"ASYNC_GATEWAY\"," +
                "\"timeoutMs\": 1000" +
                "}";

        mockMvc.perform(post("/api/threadpool-preset/submit/sync")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("POOL_SHUTDOWN"));
    }
}
