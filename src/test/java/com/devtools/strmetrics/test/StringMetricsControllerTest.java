package com.devtools.strmetrics.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.strmetrics.CharCountMode;
import com.devtools.strmetrics.LineSeparatorMode;
import com.devtools.strmetrics.StringMetricsController;
import com.devtools.strmetrics.StringMetricsException;
import com.devtools.strmetrics.StringMetricsRequest;
import com.devtools.strmetrics.StringMetricsResult;
import com.devtools.strmetrics.StringMetricsService;
import com.devtools.strmetrics.TrailingNewlineMode;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class StringMetricsControllerTest {

    private MockMvc mockMvc;
    private StringMetricsService service;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        service = Mockito.mock(StringMetricsService.class);
        StringMetricsController controller = new StringMetricsController(service);
        mockMvc = standaloneSetup(controller).build();
        objectMapper = new ObjectMapper();
    }

    @Test
    void testMeasureSuccess() throws Exception {
        StringMetricsResult mockResult = new StringMetricsResult(
                13, 13, 1, 13, "UTF-8", false,
                LineSeparatorMode.LF_ONLY,
                CharCountMode.CODE_POINTS,
                TrailingNewlineMode.COUNT_AS_LINE
        );

        when(service.measure(any(StringMetricsRequest.class))).thenReturn(mockResult);

        StringMetricsRequest request = StringMetricsRequest.fromText("Hello, World!");

        mockMvc.perform(post("/api/strmetrics/measure")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.codePointCount").value(13))
                .andExpect(jsonPath("$.data.byteCount").value(13))
                .andExpect(jsonPath("$.data.charsetName").value("UTF-8"));
    }

    @Test
    void testMeasureUnsupportedCharset() throws Exception {
        when(service.measure(any(StringMetricsRequest.class)))
                .thenThrow(new StringMetricsException("UNSUPPORTED_CHARSET", "Unsupported charset: INVALID"));

        String requestJson = "{\"text\":\"test\",\"charsetName\":\"INVALID\"}";

        mockMvc.perform(post("/api/strmetrics/measure")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNSUPPORTED_CHARSET"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testMeasureTextTooLong() throws Exception {
        when(service.measure(any(StringMetricsRequest.class)))
                .thenThrow(new StringMetricsException("TEXT_TOO_LONG", "Text exceeds maximum length", "abc..."));

        String requestJson = "{\"text\":\"very long text\",\"maxTextLength\":5}";

        mockMvc.perform(post("/api/strmetrics/measure")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TEXT_TOO_LONG"))
                .andExpect(jsonPath("$.snippet").exists());
    }
}
