package com.devtools.idn.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class IdnControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testConvertSuccessAsciiToPunycode() throws Exception {
        String requestBody = "{\"domain\": \"example.com\", \"direction\": \"TO_PUNYCODE\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.outputDomain").value("example.com"))
                .andExpect(jsonPath("$.data.direction").value("TO_PUNYCODE"))
                .andExpect(jsonPath("$.errorCode").doesNotExist());
    }

    @Test
    void testConvertSuccessToUnicode() throws Exception {
        String requestBody = "{\"domain\": \"EXAMPLE.COM\", \"direction\": \"TO_UNICODE\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.outputDomain").value("example.com"));
    }

    @Test
    void testConvertErrorEmptyDomain() throws Exception {
        String requestBody = "{\"domain\": \"\", \"direction\": \"TO_PUNYCODE\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_DOMAIN"))
                .andExpect(jsonPath("$.errorComponent").value("domain"));
    }

    @Test
    void testConvertErrorNullDomain() throws Exception {
        String requestBody = "{\"direction\": \"TO_PUNYCODE\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testConvertErrorEmptyLabel() throws Exception {
        String requestBody = "{\"domain\": \"example..com\", \"direction\": \"TO_PUNYCODE\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_LABEL"));
    }

    @Test
    void testConvertErrorInvalidDirection() throws Exception {
        String requestBody = "{\"domain\": \"example.com\", \"direction\": \"INVALID\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_DIRECTION"));
    }

    @Test
    void testBatchConvertSuccess() throws Exception {
        String requestBody = "{\"items\": [" +
                "{\"domain\": \"test1.com\"}, " +
                "{\"domain\": \"test2.org\"}" +
                "], \"direction\": \"TO_PUNYCODE\"}";

        mockMvc.perform(post("/api/idn/batch/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(2))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.items[0].success").value(true))
                .andExpect(jsonPath("$.data.items[1].success").value(true));
    }

    @Test
    void testBatchConvertWithError() throws Exception {
        String requestBody = "{\"items\": [" +
                "{\"domain\": \"test1.com\"}, " +
                "{\"domain\": \"\"}, " +
                "{\"domain\": \"test3.org\"}" +
                "], \"failFast\": false}";

        mockMvc.perform(post("/api/idn/batch/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.failureCount").value(1))
                .andExpect(jsonPath("$.data.items[1].success").value(false))
                .andExpect(jsonPath("$.data.items[1].errorCode").value("EMPTY_DOMAIN"));
    }

    @Test
    void testBatchConvertFailFast() throws Exception {
        String requestBody = "{\"items\": [" +
                "{\"domain\": \"test1.com\"}, " +
                "{\"domain\": \"\"}, " +
                "{\"domain\": \"test3.org\"}" +
                "], \"failFast\": true}";

        mockMvc.perform(post("/api/idn/batch/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.items[2].errorCode").value("SKIPPED"));
    }

    @Test
    void testBatchConvertTooLarge() throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"items\": [");
        for (int i = 0; i < 150; i++) {
            if (i > 0) sb.append(",");
            sb.append("{\"domain\": \"test").append(i).append(".com\"}");
        }
        sb.append("]}");

        mockMvc.perform(post("/api/idn/batch/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(sb.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("BATCH_TOO_LARGE"));
    }

    @Test
    void testConvertPreserveTrailingDot() throws Exception {
        String requestBody = "{\"domain\": \"example.com.\", \"direction\": \"TO_PUNYCODE\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outputDomain").value("example.com."));
    }

    @Test
    void testConvertTrimWhitespace() throws Exception {
        String requestBody = "{\"domain\": \"  example.com  \", \"direction\": \"TO_PUNYCODE\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outputDomain").value("example.com"));
    }

    @Test
    void testConvertNoLowerCase() throws Exception {
        String requestBody = "{\"domain\": \"EXAMPLE.COM\", \"direction\": \"TO_UNICODE\", \"lowerCaseOutput\": false}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.outputDomain").value("EXAMPLE.COM"));
    }

    @Test
    void testConvertErrorLabelTooLong() throws Exception {
        StringBuilder longLabel = new StringBuilder();
        for (int i = 0; i < 70; i++) {
            longLabel.append('a');
        }
        String requestBody = "{\"domain\": \"" + longLabel + ".com\", \"direction\": \"TO_PUNYCODE\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("LABEL_TOO_LONG"));
    }

    @Test
    void testSuccessResponseHasData() throws Exception {
        String requestBody = "{\"domain\": \"test.com\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.data.labelCount").value(2))
                .andExpect(jsonPath("$.errorCode").doesNotExist());
    }

    @Test
    void testErrorResponseStructure() throws Exception {
        String requestBody = "{\"domain\": \"\"}";

        mockMvc.perform(post("/api/idn/convert")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.errorCode").exists())
                .andExpect(jsonPath("$.errorMessage").exists());
    }
}
