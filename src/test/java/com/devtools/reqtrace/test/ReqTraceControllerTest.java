package com.devtools.reqtrace.test;

import com.devtools.reqtrace.ReqTraceConfig;
import com.devtools.reqtrace.ReqTraceRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ReqTraceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testExtractLocalGenerateSuccess() throws Exception {
        ReqTraceRequest request = new ReqTraceRequest(null);
        String json = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/reqtrace/extract")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(header().exists(ReqTraceConfig.TRACE_ID_HEADER))
                .andExpect(header().exists(ReqTraceConfig.SPAN_ID_HEADER))
                .andReturn();

        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        String traceId = node.path("data").path("traceId").asText();
        assertFalse(traceId.isEmpty());
        assertEquals(32, traceId.length());
    }

    @Test
    void testExtractTransmitExistingHeader() throws Exception {
        String traceId = "test-trace-001";
        String spanId = "test-span-001";
        Map<String, String> headers = new HashMap<>();
        headers.put(ReqTraceConfig.TRACE_ID_HEADER, traceId);
        headers.put(ReqTraceConfig.SPAN_ID_HEADER, spanId);

        ReqTraceRequest request = new ReqTraceRequest(headers);
        String json = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/reqtrace/extract")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(header().string(ReqTraceConfig.TRACE_ID_HEADER, traceId))
                .andExpect(header().string(ReqTraceConfig.SPAN_ID_HEADER, spanId))
                .andReturn();

        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        assertEquals(traceId, node.path("data").path("traceId").asText());
        assertEquals(spanId, node.path("data").path("spanId").asText());
    }

    @Test
    void testExtractIllegalLengthError() throws Exception {
        String longId = "a".repeat(ReqTraceConfig.MAX_TRACE_ID_LENGTH + 1);
        Map<String, String> headers = new HashMap<>();
        headers.put(ReqTraceConfig.TRACE_ID_HEADER, longId);

        ReqTraceRequest request = new ReqTraceRequest(headers);
        String json = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/reqtrace/extract")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value(ReqTraceConfig.ERROR_ILLEGAL_LENGTH));
    }

    @Test
    void testExtractIllegalCharsetError() throws Exception {
        Map<String, String> headers = new HashMap<>();
        headers.put(ReqTraceConfig.TRACE_ID_HEADER, "has space");

        ReqTraceRequest request = new ReqTraceRequest(headers);
        String json = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/reqtrace/extract")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.errorCode").value(ReqTraceConfig.ERROR_ILLEGAL_CHARSET));
    }

    @Test
    void testExtractHeadersOverflow() throws Exception {
        Map<String, String> headers = new HashMap<>();
        for (int i = 0; i < ReqTraceConfig.MAX_HEADERS_COUNT + 1; i++) {
            headers.put("h-" + i, "v-" + i);
        }
        ReqTraceRequest request = new ReqTraceRequest(headers);
        String json = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/reqtrace/extract")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.errorCode").value(ReqTraceConfig.ERROR_HEADERS_OVERFLOW));
    }

    @Test
    void testNestedHandoffApi() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/reqtrace/nested")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(header().exists(ReqTraceConfig.TRACE_ID_HEADER))
                .andReturn();

        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(node.path("success").asBoolean());
        assertNotNull(node.path("data").path("traceId").asText());
        assertNull(node.path("data").path("errorCode").asText(null));
    }

    @Test
    void testClearApi() throws Exception {
        mockMvc.perform(post("/api/reqtrace/clear"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
