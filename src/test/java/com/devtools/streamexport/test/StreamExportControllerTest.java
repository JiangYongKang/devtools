package com.devtools.streamexport.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.devtools.streamexport.StreamExportController;
import com.devtools.streamexport.StreamExportService;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class StreamExportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testExportSuccess() throws Exception {
        List<String> columns = Arrays.asList("name", "age", "city");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("Alice", "30", "New York"));
        rows.add(Arrays.asList("Bob", "25", "Los Angeles"));

        StreamExportController.ApiExportRequest request = new StreamExportController.ApiExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1000L,
                30000L,
                1000,
                8192,
                columns,
                rows
        );

        String requestBody = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/streamexport/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.totalRows").value(2))
                .andExpect(jsonPath("$.data.writtenRows").value(2))
                .andExpect(jsonPath("$.data.errorCode").doesNotExist())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        Map<String, Object> json = objectMapper.readValue(responseBody, HashMap.class);
        Map<String, Object> data = (Map<String, Object>) json.get("data");
        String content = (String) data.get("content");

        assert content != null;
        assert content.contains("name,age,city");
        assert content.contains("Alice,30,New York");
        assert content.contains("Bob,25,Los Angeles");
    }

    @Test
    void testExportWithInvalidColumn() throws Exception {
        List<String> columns = Arrays.asList("valid", "");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("a", "b"));

        StreamExportController.ApiExportRequest request = new StreamExportController.ApiExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1000L,
                30000L,
                1000,
                8192,
                columns,
                rows
        );

        String requestBody = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/streamexport/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.errorCode").value(StreamExportService.getErrorCodeInvalidColumn()));
    }

    @Test
    void testExportWithColumnCountExceeded() throws Exception {
        List<String> columns = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            columns.add("col-" + i);
        }
        List<List<String>> rows = new ArrayList<>();

        StreamExportController.ApiExportRequest request = new StreamExportController.ApiExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1000L,
                30000L,
                50,
                8192,
                columns,
                rows
        );

        String requestBody = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/streamexport/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.errorCode").value(StreamExportService.getErrorCodeColumnCountExceeded()));
    }

    @Test
    void testExportWithRowWidthExceeded() throws Exception {
        List<String> columns = Arrays.asList("id", "data");

        StringBuilder hugeValue = new StringBuilder();
        for (int i = 0; i < 10000; i++) {
            hugeValue.append('x');
        }

        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("1", hugeValue.toString()));

        StreamExportController.ApiExportRequest request = new StreamExportController.ApiExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1000L,
                30000L,
                1000,
                1000,
                columns,
                rows
        );

        String requestBody = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/streamexport/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.errorCode").value(StreamExportService.getErrorCodeRowWidthExceeded()));
    }

    @Test
    void testExportWithNullRequest() throws Exception {
        mockMvc.perform(post("/api/streamexport/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testExportWithNullRows() throws Exception {
        Map<String, Object> requestMap = new HashMap<>();
        requestMap.put("columns", Arrays.asList("a", "b"));
        requestMap.put("rows", null);

        String requestBody = objectMapper.writeValueAsString(requestMap);

        mockMvc.perform(post("/api/streamexport/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testExportWithEmptyRows() throws Exception {
        List<String> columns = Arrays.asList("name", "age");
        List<List<String>> rows = new ArrayList<>();

        StreamExportController.ApiExportRequest request = new StreamExportController.ApiExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                true,
                1000L,
                30000L,
                1000,
                8192,
                columns,
                rows
        );

        String requestBody = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/streamexport/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.totalRows").value(0))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        Map<String, Object> json = objectMapper.readValue(responseBody, HashMap.class);
        Map<String, Object> data = (Map<String, Object>) json.get("data");
        String content = (String) data.get("content");

        assert content != null;
        assert content.contains("name,age");
    }

    @Test
    void testExportResponseStructure() throws Exception {
        List<String> columns = Arrays.asList("a");
        List<List<String>> rows = new ArrayList<>();
        rows.add(Arrays.asList("1"));

        StreamExportController.ApiExportRequest request = new StreamExportController.ApiExportRequest(
                "UTF-8",
                "\n",
                ",",
                "\"",
                false,
                1000L,
                30000L,
                1000,
                8192,
                columns,
                rows
        );

        String requestBody = objectMapper.writeValueAsString(request);

        MvcResult result = mockMvc.perform(post("/api/streamexport/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        Map<String, Object> json = objectMapper.readValue(responseBody, HashMap.class);

        assert json.containsKey("success");
        assert json.containsKey("data");
        assert (Boolean) json.get("success");

        Map<String, Object> data = (Map<String, Object>) json.get("data");
        assert data.containsKey("status");
        assert data.containsKey("totalRows");
        assert data.containsKey("writtenRows");
        assert data.containsKey("writtenBytes");
        assert data.containsKey("hadReplacement");
        assert data.containsKey("content");
    }
}
