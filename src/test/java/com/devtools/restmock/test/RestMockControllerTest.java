package com.devtools.restmock.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class RestMockControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void testValidateSuccess() throws Exception {
        String requestBody = """
                {
                    "rules": [
                        {
                            "path": "/api/users",
                            "method": "GET",
                            "statusCode": 200,
                            "headers": {"Content-Type": "application/json"},
                            "body": "{\\"users\\": []}",
                            "contentType": "application/json",
                            "bodyTemplateType": "json",
                            "priority": 10
                        },
                        {
                            "path": "/api/users/{id}",
                            "method": "GET",
                            "statusCode": 200,
                            "body": "{\\"id\\": \\"{{userId}}\\", \\"name\\": \\"Test\\"}",
                            "priority": 5
                        }
                    ]
                }
                """;

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/restmock/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andReturn();

        assertEquals(200, result.getResponse().getStatus());

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(response.get("success").asBoolean());
        assertTrue(response.get("errorCode").isNull());

        JsonNode data = response.get("data");
        assertNotNull(data);
        assertEquals(2, data.get("totalRules").asInt());
        assertEquals(2, data.get("validRules").asInt());
        assertEquals(0, data.get("invalidRules").asInt());
        assertEquals(0, data.get("conflictGroups").asInt());

        JsonNode summaries = data.get("summaries");
        assertEquals(2, summaries.size());

        JsonNode s0 = summaries.get(0);
        assertEquals("/api/users", s0.get("path").asText());
        assertEquals("GET", s0.get("method").asText());
        assertEquals(200, s0.get("statusCode").asInt());
        assertEquals(10, s0.get("priority").asInt());
        assertEquals("STATIC", s0.get("pathType").asText());

        JsonNode s1 = summaries.get(1);
        assertEquals("/api/users/{id}", s1.get("path").asText());
        assertTrue(s1.get("hasTemplatePlaceholders").asBoolean());
        assertEquals(1, s1.get("placeholders").size());
        assertEquals("userId", s1.get("placeholders").get(0).asText());
        assertEquals("PATH_PARAMETER", s1.get("pathType").asText());
    }

    @Test
    void testValidateWithPathConflict() throws Exception {
        String requestBody = """
                {
                    "rules": [
                        {
                            "path": "/api/users",
                            "method": "GET",
                            "statusCode": 200,
                            "body": "{}",
                            "priority": 0
                        },
                        {
                            "path": "/api/users",
                            "method": "GET",
                            "statusCode": 201,
                            "body": "{\\"id\\": 1}",
                            "priority": 0
                        }
                    ],
                    "enablePathConflictDetection": true
                }
                """;

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/restmock/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andReturn();

        assertEquals(200, result.getResponse().getStatus());

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(response.get("success").asBoolean());

        JsonNode data = response.get("data");
        assertEquals(2, data.get("totalRules").asInt());
        assertEquals(2, data.get("validRules").asInt());
        assertEquals(1, data.get("conflictGroups").asInt());

        JsonNode conflicts = data.get("conflicts");
        assertEquals(1, conflicts.size());

        JsonNode conflict = conflicts.get(0);
        assertEquals("EXACT_PATH", conflict.get("conflictType").asText());
        assertEquals("/api/users", conflict.get("pathPattern").asText());
        assertEquals("GET", conflict.get("method").asText());
        assertNotNull(conflict.get("suggestedFix").asText());
    }

    @Test
    void testValidateInvalidMethod() throws Exception {
        String requestBody = """
                {
                    "rules": [
                        {
                            "path": "/api/test",
                            "method": "INVALID",
                            "statusCode": 200,
                            "body": "{}"
                        }
                    ]
                }
                """;

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/restmock/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andReturn();

        assertEquals(200, result.getResponse().getStatus());

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(response.get("success").asBoolean());

        JsonNode data = response.get("data");
        assertEquals(1, data.get("totalRules").asInt());
        assertEquals(0, data.get("validRules").asInt());
        assertEquals(1, data.get("invalidRules").asInt());

        JsonNode errors = data.get("errors");
        assertEquals(1, errors.size());

        JsonNode error = errors.get(0);
        assertEquals("INVALID_METHOD", error.get("errorCode").asText());
        assertEquals(0, error.get("ruleIndex").asInt());
        assertEquals("method", error.get("field").asText());
    }

    @Test
    void testValidateInvalidJsonBody() throws Exception {
        String requestBody = """
                {
                    "rules": [
                        {
                            "path": "/api/test",
                            "method": "GET",
                            "statusCode": 200,
                            "body": "{invalid json",
                            "bodyTemplateType": "json"
                        }
                    ]
                }
                """;

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/restmock/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andReturn();

        assertEquals(200, result.getResponse().getStatus());

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(response.get("success").asBoolean());

        JsonNode data = response.get("data");
        assertEquals(1, data.get("totalRules").asInt());
        assertEquals(0, data.get("validRules").asInt());

        JsonNode errors = data.get("errors");
        assertEquals(1, errors.size());

        JsonNode error = errors.get(0);
        assertEquals("INVALID_BODY_TEMPLATE", error.get("errorCode").asText());
        assertEquals("body", error.get("field").asText());
        assertNotNull(error.get("snippet").asText());
    }

    @Test
    void testValidateEmptyRules() throws Exception {
        String requestBody = """
                {
                    "rules": []
                }
                """;

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/restmock/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andReturn();

        assertEquals(200, result.getResponse().getStatus());

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(response.get("success").asBoolean());

        JsonNode data = response.get("data");
        assertEquals(0, data.get("totalRules").asInt());
        assertEquals(0, data.get("validRules").asInt());
        assertEquals(0, data.get("conflictGroups").asInt());
        assertTrue(data.get("summaries").isEmpty());
        assertTrue(data.get("conflicts").isEmpty());
        assertTrue(data.get("errors").isEmpty());
    }

    @Test
    void testValidateResponseStructure() throws Exception {
        String requestBody = """
                {
                    "rules": [
                        {
                            "path": "/api/health",
                            "method": "GET",
                            "statusCode": 200,
                            "body": "{\\"status\\": \\"ok\\"}",
                            "priority": 100
                        }
                    ],
                    "maxRuleCount": 10,
                    "maxRuleBytes": 65536,
                    "enablePathConflictDetection": true
                }
                """;

        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.post("/api/restmock/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andReturn();

        assertEquals(200, result.getResponse().getStatus());

        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(response.has("success"));
        assertTrue(response.has("data"));
        assertTrue(response.has("errorCode"));
        assertTrue(response.has("errorMessage"));
        assertTrue(response.has("snippet"));
        assertTrue(response.has("ruleIndex"));
        assertTrue(response.has("field"));

        assertTrue(response.get("success").asBoolean());
        assertNotNull(response.get("data"));

        JsonNode data = response.get("data");
        assertTrue(data.has("totalRules"));
        assertTrue(data.has("validRules"));
        assertTrue(data.has("invalidRules"));
        assertTrue(data.has("conflictGroups"));
        assertTrue(data.has("summaries"));
        assertTrue(data.has("conflicts"));
        assertTrue(data.has("errors"));
        assertTrue(data.has("normalizedHash"));

        assertNotNull(data.get("normalizedHash").asText());
        assertFalse(data.get("normalizedHash").asText().isEmpty());
    }
}
