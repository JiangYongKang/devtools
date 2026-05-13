package com.devtools.csvimport.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class CsvImportControllerContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testMultiColumnSuccessValidation() throws Exception {
        String csv = "Name,Age,Email\nAlice,30,alice@example.com\nBob,25,bob@example.com";
        String base64Csv = Base64.getEncoder().encodeToString(csv.getBytes(StandardCharsets.UTF_8));

        List<Map<String, Object>> constraints = List.of(
                Map.of("columnName", "Name", "type", "NOT_BLANK"),
                Map.of("columnName", "Age", "type", "POSITIVE_INTEGER"),
                Map.of("columnName", "Email", "type", "EMAIL")
        );

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("csvBase64", base64Csv);
        requestBody.put("encoding", "UTF-8");
        requestBody.put("columnConstraints", constraints);

        String jsonBody = objectMapper.writeValueAsString(requestBody);

        mockMvc.perform(post("/api/csvimport/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalLogicalRows").value(2))
                .andExpect(jsonPath("$.data.validRows").value(2))
                .andExpect(jsonPath("$.data.invalidRows").value(0))
                .andExpect(jsonPath("$.data.totalViolations").value(0))
                .andExpect(jsonPath("$.data.violationsTruncated").value(false))
                .andExpect(jsonPath("$.data.violations").isArray())
                .andExpect(jsonPath("$.data.violations.length()").value(0));
    }

    @Test
    void testCrossColumnFailure() throws Exception {
        String csv = "Start,End\n2024-01-10,2024-01-05\n2024-01-01,2024-01-10";
        String base64Csv = Base64.getEncoder().encodeToString(csv.getBytes(StandardCharsets.UTF_8));

        List<Map<String, Object>> crossRules = List.of(
                Map.of(
                        "ruleId", "end_after_start",
                        "targetColumns", List.of("End"),
                        "dependentColumns", List.of("Start"),
                        "expression", "End > Start",
                        "errorCode", "END_BEFORE_START",
                        "message", "End date must be after start date",
                        "priority", 1,
                        "failFast", false
                )
        );

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("csvBase64", base64Csv);
        requestBody.put("encoding", "UTF-8");
        requestBody.put("crossColumnRules", crossRules);

        String jsonBody = objectMapper.writeValueAsString(requestBody);

        mockMvc.perform(post("/api/csvimport/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalLogicalRows").value(2))
                .andExpect(jsonPath("$.data.validRows").value(1))
                .andExpect(jsonPath("$.data.invalidRows").value(1))
                .andExpect(jsonPath("$.data.totalViolations").value(1))
                .andExpect(jsonPath("$.data.violations[0].ruleId").value("end_after_start"))
                .andExpect(jsonPath("$.data.violations[0].errorCode").value("END_BEFORE_START"));
    }

    @Test
    void testRowsOverflow() throws Exception {
        StringBuilder csvBuilder = new StringBuilder("Value\n");
        for (int i = 0; i < 20; i++) {
            csvBuilder.append("row").append(i).append("\n");
        }
        String csv = csvBuilder.toString();
        String base64Csv = Base64.getEncoder().encodeToString(csv.getBytes(StandardCharsets.UTF_8));

        List<Map<String, Object>> constraints = List.of(
                Map.of("columnName", "Value", "type", "NOT_BLANK")
        );

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("csvBase64", base64Csv);
        requestBody.put("encoding", "UTF-8");
        requestBody.put("maxRows", 10);
        requestBody.put("columnConstraints", constraints);

        String jsonBody = objectMapper.writeValueAsString(requestBody);

        mockMvc.perform(post("/api/csvimport/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("ROWS_TOO_MANY"));
    }

    @Test
    void testInvalidBase64Error() throws Exception {
        List<Map<String, Object>> constraints = List.of(
                Map.of("columnName", "Value", "type", "NOT_BLANK")
        );

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("csvBase64", "!@#$%^&*()");
        requestBody.put("encoding", "UTF-8");
        requestBody.put("columnConstraints", constraints);

        String jsonBody = objectMapper.writeValueAsString(requestBody);

        mockMvc.perform(post("/api/csvimport/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_BASE64"));
    }

    @Test
    void testMalformedCsvError() throws Exception {
        String csv = "Name,Value\nAlice,\"unterminated";
        String base64Csv = Base64.getEncoder().encodeToString(csv.getBytes(StandardCharsets.UTF_8));

        List<Map<String, Object>> constraints = List.of(
                Map.of("columnName", "Name", "type", "NOT_BLANK")
        );

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("csvBase64", base64Csv);
        requestBody.put("encoding", "UTF-8");
        requestBody.put("columnConstraints", constraints);

        String jsonBody = objectMapper.writeValueAsString(requestBody);

        mockMvc.perform(post("/api/csvimport/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNTERMINATED_QUOTE"));
    }

    @Test
    void testEmptyInputError() throws Exception {
        List<Map<String, Object>> constraints = List.of(
                Map.of("columnName", "Value", "type", "NOT_BLANK")
        );

        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("csvBase64", "");
        requestBody.put("encoding", "UTF-8");
        requestBody.put("columnConstraints", constraints);

        String jsonBody = objectMapper.writeValueAsString(requestBody);

        mockMvc.perform(post("/api/csvimport/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_INPUT"));
    }
}
