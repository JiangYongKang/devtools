package com.devtools.batchshard.test;

import com.devtools.batchshard.api.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.ArrayList;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class BatchShardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testExecuteSuccess() throws Exception {
        List<BatchShardApiRequest.BatchShardApiItem> items = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            items.add(new BatchShardApiRequest.BatchShardApiItem("key_" + i, "value_" + i));
        }
        BatchShardApiRequest request = new BatchShardApiRequest(2, 4, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/batchshard/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.totalShards").value(4))
                .andExpect(jsonPath("$.data.completedShards").value(4))
                .andExpect(jsonPath("$.data.totalElements").value(8))
                .andExpect(jsonPath("$.data.processedElements").value(8));
    }

    @Test
    void testExecuteWithParallelismIllegal() throws Exception {
        List<BatchShardApiRequest.BatchShardApiItem> items = List.of(
                new BatchShardApiRequest.BatchShardApiItem("key1", "value1")
        );
        BatchShardApiRequest request = new BatchShardApiRequest(100, 4, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/batchshard/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("PARALLELISM_ILLEGAL"))
                .andExpect(jsonPath("$.maxAllowed").value(16));
    }

    @Test
    void testExecuteWithShardOverflow() throws Exception {
        List<BatchShardApiRequest.BatchShardApiItem> items = List.of(
                new BatchShardApiRequest.BatchShardApiItem("key1", "value1")
        );
        BatchShardApiRequest request = new BatchShardApiRequest(2, 2000, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/batchshard/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("SHARD_OVERFLOW"))
                .andExpect(jsonPath("$.maxAllowed").value(1024));
    }

    @Test
    void testExecuteWithNullRequest() throws Exception {
        mockMvc.perform(post("/api/batchshard/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testExecuteWithEmptyItems() throws Exception {
        BatchShardApiRequest request = new BatchShardApiRequest(2, 4, List.of());
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/batchshard/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testExecuteWithNullShardKey() throws Exception {
        List<BatchShardApiRequest.BatchShardApiItem> items = List.of(
                new BatchShardApiRequest.BatchShardApiItem(null, "value1")
        );
        BatchShardApiRequest request = new BatchShardApiRequest(2, 4, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/batchshard/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testExecuteResponseStructure() throws Exception {
        List<BatchShardApiRequest.BatchShardApiItem> items = List.of(
                new BatchShardApiRequest.BatchShardApiItem("key1", "value1"),
                new BatchShardApiRequest.BatchShardApiItem("key2", "value2")
        );
        BatchShardApiRequest request = new BatchShardApiRequest(2, 2, items);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/batchshard/execute")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.jobId").exists())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.startedAt").exists())
                .andExpect(jsonPath("$.data.completedAt").exists())
                .andExpect(jsonPath("$.data.shardProgresses").isArray())
                .andExpect(jsonPath("$.data.shardProgresses.length()").value(2));
    }
}
