package com.devtools.featflag.test;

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
import com.devtools.featflag.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@SpringBootTest
@AutoConfigureMockMvc
class FeatFlagControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FeatFlagService featFlagService;

    private static final String NAMESPACE = "test";
    private static final String VERSION = "v1";

    @BeforeEach
    void setUp() {
        Map<String, FlagConfig> flags = new HashMap<>();
        flags.put("feature_on", new FlagConfig(
                "feature_on", NAMESPACE, VERSION, FlagConfig.FlagType.BOOLEAN,
                true, 100, null, null, null
        ));
        flags.put("feature_off", new FlagConfig(
                "feature_off", NAMESPACE, VERSION, FlagConfig.FlagType.BOOLEAN,
                false, 0, null, null, null
        ));
        flags.put("feature_50pct", new FlagConfig(
                "feature_50pct", NAMESPACE, VERSION, FlagConfig.FlagType.BOOLEAN,
                false, 50, null, null, "salt_test"
        ));
        featFlagService.loadLocalSnapshot(new FlagSnapshot(NAMESPACE, VERSION, flags));
    }

    @Test
    void testEvaluateSuccess() throws Exception {
        List<EvalApiRequest.EvalApiItem> items = List.of(
                new EvalApiRequest.EvalApiItem("feature_on", "user123"),
                new EvalApiRequest.EvalApiItem("feature_off", "user456")
        );
        EvalApiRequest request = new EvalApiRequest(NAMESPACE, VERSION, null, false, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/featflag/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.items[0].enabled").value(true))
                .andExpect(jsonPath("$.data.items[1].enabled").value(false));
    }

    @Test
    void testEvaluateWithUnknownKey() throws Exception {
        List<EvalApiRequest.EvalApiItem> items = List.of(
                new EvalApiRequest.EvalApiItem("feature_on", "user123"),
                new EvalApiRequest.EvalApiItem("unknown_key", "user456")
        );
        EvalApiRequest request = new EvalApiRequest(NAMESPACE, VERSION, null, false, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/featflag/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.successCount").value(1))
                .andExpect(jsonPath("$.data.errorCount").value(1))
                .andExpect(jsonPath("$.data.items[1].errorCode").value("UNKNOWN_KEY"));
    }

    @Test
    void testEvaluateWithBatchSizeExceeded() throws Exception {
        List<EvalApiRequest.EvalApiItem> items = new java.util.ArrayList<>();
        for (int i = 0; i <= FeatFlagService.getMaxBatchSize(); i++) {
            items.add(new EvalApiRequest.EvalApiItem("key" + i, "user"));
        }
        EvalApiRequest request = new EvalApiRequest(NAMESPACE, VERSION, null, false, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/featflag/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_SIZE_EXCEEDED"));
    }

    @Test
    void testEvaluateWithNullRequest() throws Exception {
        mockMvc.perform(post("/api/featflag/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testEvaluateWithEmptyItems() throws Exception {
        EvalApiRequest request = new EvalApiRequest(NAMESPACE, VERSION, null, false, List.of());
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/featflag/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testEvaluateWithMissingLocalVersion() throws Exception {
        List<EvalApiRequest.EvalApiItem> items = List.of(
                new EvalApiRequest.EvalApiItem("feature_on", "user123")
        );
        EvalApiRequest request = new EvalApiRequest(NAMESPACE, null, null, false, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/featflag/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testEvaluateWithKeyTooLong() throws Exception {
        String longKey = "a".repeat(300);
        List<EvalApiRequest.EvalApiItem> items = List.of(
                new EvalApiRequest.EvalApiItem("feature_on", longKey)
        );
        EvalApiRequest request = new EvalApiRequest(NAMESPACE, VERSION, null, false, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/featflag/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.items[0].errorCode").value("KEY_TOO_LONG"));
    }

    @Test
    void testEvaluateResponseStructure() throws Exception {
        List<EvalApiRequest.EvalApiItem> items = List.of(
                new EvalApiRequest.EvalApiItem("feature_on", "user123")
        );
        EvalApiRequest request = new EvalApiRequest(NAMESPACE, VERSION, null, false, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/featflag/evaluate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(1))
                .andExpect(jsonPath("$.data.items[0].flagKey").value("feature_on"))
                .andExpect(jsonPath("$.data.items[0].source").value("LOCAL"))
                .andExpect(jsonPath("$.data.items[0].version").value(VERSION))
                .andExpect(jsonPath("$.data.items[0].hasConflict").value(false))
                .andExpect(jsonPath("$.data.items[0].remoteUnavailable").value(false));
    }
}
