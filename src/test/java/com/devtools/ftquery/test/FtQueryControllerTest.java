package com.devtools.ftquery.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.devtools.ftquery.*;

import java.util.List;

@SpringBootTest
@AutoConfigureMockMvc
class FtQueryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testBuildSuccess() throws Exception {
        FtQueryApiRequest request = new FtQueryApiRequest(
                "NEUTRAL",
                new FtQueryApiRequest.Node(
                        "AND", null, null,
                        List.of(
                                new FtQueryApiRequest.Node("EQ", "user_name", "Alice", null),
                                new FtQueryApiRequest.Node("GTE", "user_age", 18, null)
                        )
                )
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.query").exists())
                .andExpect(jsonPath("$.data.nodeCount").value(3));
    }

    @Test
    void testBuildComplexBooleanQuery() throws Exception {
        FtQueryApiRequest request = new FtQueryApiRequest(
                "NEUTRAL",
                new FtQueryApiRequest.Node(
                        "OR", null, null,
                        List.of(
                                new FtQueryApiRequest.Node("EQ", "region_code", "US", null),
                                new FtQueryApiRequest.Node(
                                        "NOT", null, null,
                                        List.of(new FtQueryApiRequest.Node("EQ", "user_status", "inactive", null))
                                )
                        )
                )
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.query").exists());
    }

    @Test
    void testBuildWithEscapeExample() throws Exception {
        FtQueryApiRequest request = new FtQueryApiRequest(
                "NEUTRAL",
                new FtQueryApiRequest.Node("CONTAINS", "user_name", "test\"value", null)
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.query").exists());
    }

    @Test
    void testBuildWithUnregisteredField() throws Exception {
        FtQueryApiRequest request = new FtQueryApiRequest(
                "NEUTRAL",
                new FtQueryApiRequest.Node("EQ", "unknown_field", "value", null)
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNREGISTERED_FIELD"));
    }

    @Test
    void testBuildWithDepthExceeded() throws Exception {
        FtQueryApiRequest.Node deep = new FtQueryApiRequest.Node("EQ", "user_id", 1, null);
        for (int i = 0; i <= 10; i++) {
            deep = new FtQueryApiRequest.Node("NOT", null, null, List.of(deep));
        }
        FtQueryApiRequest request = new FtQueryApiRequest("NEUTRAL", deep);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("DEPTH_EXCEEDED"));
    }

    @Test
    void testBuildWithNullRoot() throws Exception {
        FtQueryApiRequest request = new FtQueryApiRequest("NEUTRAL", null);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_ROOT"));
    }

    @Test
    void testBuildWithUnknownOperator() throws Exception {
        FtQueryApiRequest request = new FtQueryApiRequest(
                "NEUTRAL",
                new FtQueryApiRequest.Node("INVALID_OP", "user_name", "Alice", null)
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNKNOWN_OPERATOR"));
    }

    @Test
    void testValidateSuccess() throws Exception {
        FtQueryApiRequest request = new FtQueryApiRequest(
                "NEUTRAL",
                new FtQueryApiRequest.Node("EQ", "user_name", "Alice", null)
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(true));
    }

    @Test
    void testValidateWithUnregisteredField() throws Exception {
        FtQueryApiRequest request = new FtQueryApiRequest(
                "NEUTRAL",
                new FtQueryApiRequest.Node("EQ", "bad_field", "value", null)
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNREGISTERED_FIELD"));
    }

    @Test
    void testBuildWithInjectionAttempt() throws Exception {
        String maliciousValue = "value\" OR 1=1 --";
        FtQueryApiRequest request = new FtQueryApiRequest(
                "NEUTRAL",
                new FtQueryApiRequest.Node("EQ", "user_name", maliciousValue, null)
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testBuildWithInOperator() throws Exception {
        FtQueryApiRequest request = new FtQueryApiRequest(
                "NEUTRAL",
                new FtQueryApiRequest.Node("IN", "region_code", List.of("US", "EU", "AP"), null)
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.query").exists());
    }

    @Test
    void testResponseStructureValidation() throws Exception {
        FtQueryApiRequest request = new FtQueryApiRequest(
                "NEUTRAL",
                new FtQueryApiRequest.Node("EQ", "user_status", "active", null)
        );
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/ftquery/build")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.dialect").value("NEUTRAL"))
                .andExpect(jsonPath("$.data.query").exists())
                .andExpect(jsonPath("$.data.nodeCount").value(1))
                .andExpect(jsonPath("$.data.outputBytes").exists());
    }
}
