package com.devtools.csvturn.test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.devtools.csvturn.CsvTurnRequest;
import com.devtools.csvturn.InputFormat;
import com.devtools.csvturn.IrregularColumnPolicy;
import com.devtools.csvturn.OutputFormat;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class CsvTurnControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testTransformCsvToMarkdown() throws Exception {
        CsvTurnRequest request = new CsvTurnRequest(
                "Name,Age,City\nAlice,30,New York\nBob,25,Los Angeles",
                InputFormat.CSV,
                OutputFormat.MARKDOWN_TABLE
        );
        String requestBody = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/csvturn/transform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.rowCount").value(3))
                .andExpect(jsonPath("$.data.columnCount").value(3))
                .andExpect(jsonPath("$.errorCode").doesNotExist())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(responseBody);

        assertTrue(json.get("success").asBoolean());
        assertNotNull(json.get("data"));
        assertTrue(json.get("data").get("outputText").asText().contains("Alice"));
    }

    @Test
    void testTransformWithTranspose() throws Exception {
        CsvTurnRequest request = new CsvTurnRequest(
                "A,B,C\n1,2,3\n4,5,6",
                InputFormat.CSV,
                OutputFormat.CSV,
                true,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
        String requestBody = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/csvturn/transform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.transposed").value(true))
                .andExpect(jsonPath("$.data.rowCount").value(3))
                .andExpect(jsonPath("$.data.columnCount").value(3));
    }

    @Test
    void testUnterminatedQuoteError() throws Exception {
        CsvTurnRequest request = new CsvTurnRequest(
                "Name,Value\nAlice,\"unterminated",
                InputFormat.CSV,
                OutputFormat.CSV
        );
        String requestBody = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/csvturn/transform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNTERMINATED_QUOTE"));
    }

    @Test
    void testColumnMismatchError() throws Exception {
        CsvTurnRequest request = new CsvTurnRequest(
                "A,B,C\n1,2\n3,4,5",
                InputFormat.CSV,
                OutputFormat.CSV,
                false,
                true,
                null,
                null,
                IrregularColumnPolicy.ERROR,
                null,
                null,
                null,
                null
        );
        String requestBody = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/csvturn/transform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("COLUMN_MISMATCH"));
    }

    @Test
    void testNullInputTextError() throws Exception {
        Map<String, Object> requestMap = new HashMap<>();
        requestMap.put("inputText", null);
        requestMap.put("inputFormat", "CSV");
        requestMap.put("outputFormat", "CSV");
        String requestBody = objectMapper.writeValueAsString(requestMap);

        mockMvc.perform(post("/api/csvturn/transform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testEmptyInputTextError() throws Exception {
        CsvTurnRequest request = new CsvTurnRequest(
                "",
                InputFormat.CSV,
                OutputFormat.CSV
        );
        String requestBody = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/csvturn/transform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_INPUT"));
    }

    @Test
    void testTsvToCsv() throws Exception {
        CsvTurnRequest request = new CsvTurnRequest(
                "Name\tAge\tCity\nAlice\t30\tNY",
                InputFormat.TSV,
                OutputFormat.CSV
        );
        String requestBody = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/csvturn/transform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testResponseStructureSuccess() throws Exception {
        CsvTurnRequest request = new CsvTurnRequest(
                "A,B\n1,2",
                InputFormat.CSV,
                OutputFormat.CSV
        );
        String requestBody = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/csvturn/transform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("data"));
        assertTrue(json.get("success").asBoolean());
        assertFalse(json.get("data").isNull());
        assertFalse(json.has("errorCode") && !json.get("errorCode").isNull());
    }

    @Test
    void testResponseStructureError() throws Exception {
        CsvTurnRequest request = new CsvTurnRequest(
                "Name,\"unterminated",
                InputFormat.CSV,
                OutputFormat.CSV
        );
        String requestBody = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/csvturn/transform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());

        assertTrue(json.has("success"));
        assertTrue(json.has("errorCode"));
        assertTrue(json.has("errorMessage"));
        assertFalse(json.get("success").asBoolean());
        assertFalse(json.get("errorCode").isNull());
        assertFalse(json.get("errorMessage").isNull());
    }

    @Test
    void testWhitespaceToFixedWidth() throws Exception {
        CsvTurnRequest request = new CsvTurnRequest(
                "Name   Age  City\nAlice  30   NY",
                InputFormat.WHITESPACE_SEPARATED,
                OutputFormat.FIXED_WIDTH_ALIGNED
        );
        String requestBody = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/csvturn/transform")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
