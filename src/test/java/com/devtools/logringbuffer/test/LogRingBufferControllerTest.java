package com.devtools.logringbuffer.test;

import com.devtools.logringbuffer.api.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class LogRingBufferControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testWriteSuccess() throws Exception {
        LogRingBufferApiRequest request = new LogRingBufferApiRequest(
                "ERROR",
                "Test log message",
                "test-fp-001",
                "NON_BLOCKING",
                null,
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/logringbuffer/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accepted").value(true))
                .andExpect(jsonPath("$.data.dropped").value(false));
    }

    @Test
    void testWriteWithNullLevel() throws Exception {
        LogRingBufferApiRequest request = new LogRingBufferApiRequest(
                null,
                "Test message",
                null,
                null,
                null,
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/logringbuffer/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testWriteWithInvalidLevel() throws Exception {
        LogRingBufferApiRequest request = new LogRingBufferApiRequest(
                "INVALID_LEVEL",
                "Test message",
                null,
                null,
                null,
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/logringbuffer/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"));
    }

    @Test
    void testWriteWithNullMessage() throws Exception {
        LogRingBufferApiRequest request = new LogRingBufferApiRequest(
                "ERROR",
                null,
                null,
                null,
                null,
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/logringbuffer/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testSnapshotWeakConsistency() throws Exception {
        LogRingBufferApiRequest writeRequest = new LogRingBufferApiRequest(
                "ERROR",
                "Snapshot test message",
                "snap-fp",
                null,
                null,
                null,
                null
        );
        String jsonWrite = objectMapper.writeValueAsString(writeRequest);
        mockMvc.perform(post("/api/logringbuffer/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonWrite))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/logringbuffer/snapshot")
                        .param("consistency", "WEAK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.consistencyLevel").value("WEAK"))
                .andExpect(jsonPath("$.data.entries").isArray());
    }

    @Test
    void testSnapshotStrongConsistency() throws Exception {
        mockMvc.perform(get("/api/logringbuffer/snapshot")
                        .param("consistency", "STRONG"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.consistencyLevel").value("STRONG"))
                .andExpect(jsonPath("$.data.truncated").exists())
                .andExpect(jsonPath("$.data.snapshotId").exists())
                .andExpect(jsonPath("$.data.generationTimestampMs").exists());
    }

    @Test
    void testSnapshotInvalidConsistency() throws Exception {
        mockMvc.perform(get("/api/logringbuffer/snapshot")
                        .param("consistency", "INVALID"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"));
    }

    @Test
    void testMetricsEndpoint() throws Exception {
        mockMvc.perform(get("/api/logringbuffer/metrics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.capacity").exists())
                .andExpect(jsonPath("$.data.currentSize").exists())
                .andExpect(jsonPath("$.data.totalWritten").exists())
                .andExpect(jsonPath("$.data.totalAccepted").exists())
                .andExpect(jsonPath("$.data.totalDropped").exists())
                .andExpect(jsonPath("$.data.totalMerged").exists())
                .andExpect(jsonPath("$.data.totalOverwritten").exists())
                .andExpect(jsonPath("$.data.clockRewindCount").exists());
    }

    @Test
    void testBatchWrite() throws Exception {
        List<LogRingBufferApiRequest.LogEntryItem> items = List.of(
                new LogRingBufferApiRequest.LogEntryItem("ERROR", "Batch message 1", "batch-fp-1"),
                new LogRingBufferApiRequest.LogEntryItem("ERROR", "Batch message 2", "batch-fp-2"),
                new LogRingBufferApiRequest.LogEntryItem("FATAL", "Batch message 3", "batch-fp-3")
        );
        LogRingBufferApiRequest request = new LogRingBufferApiRequest(
                null, null, null, "NON_BLOCKING", null, null, items
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/logringbuffer/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accepted").value(true))
                .andExpect(jsonPath("$.data.acceptedCount").value(3));
    }

    @Test
    void testWriteWithBlockingMode() throws Exception {
        LogRingBufferApiRequest request = new LogRingBufferApiRequest(
                "ERROR",
                "Blocking write test",
                "block-fp",
                "BLOCKING_WITH_TIMEOUT",
                500L,
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/logringbuffer/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testWriteWithInvalidWriteMode() throws Exception {
        LogRingBufferApiRequest request = new LogRingBufferApiRequest(
                "INFO",
                "Test",
                null,
                "INVALID_MODE",
                null,
                null,
                null
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/logringbuffer/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PARAMETER"));
    }

    @Test
    void testNullRequestBody() throws Exception {
        mockMvc.perform(post("/api/logringbuffer/write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }
}
