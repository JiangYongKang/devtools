package com.devtools.auditlog.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

@SpringBootTest
@AutoConfigureMockMvc
class AuditLogControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    void testProcessEventSuccessWithMasking() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("templateName", "user_action");
        requestJson.put("templateVersion", "1.0.0");
        requestJson.put("eventId", "evt-api-001");
        requestJson.put("timestampMillis", 1715500800000L);

        ObjectNode payload = requestJson.putObject("payload");
        payload.put("userId", "u20001");
        payload.put("userName", "lisi");
        payload.put("action", "UPDATE_PROFILE");
        payload.put("phone", "13900139000");
        payload.put("email", "lisi@test.com");
        payload.put("idCard", "310101199003035678");
        payload.put("ipAddress", "172.16.0.50");

        mockMvc.perform(post("/api/auditlog/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.serializedJson").exists())
                .andExpect(jsonPath("$.serializedJson").value(
                        org.hamcrest.Matchers.containsString("\"userId\":\"u20001\"")))
                .andExpect(jsonPath("$.serializedJson").value(
                        org.hamcrest.Matchers.containsString("\"phone\":\"139****9000\"")))
                .andExpect(jsonPath("$.serializedJson").value(
                        org.hamcrest.Matchers.containsString("\"email\":\"****@test.com\"")))
                .andExpect(jsonPath("$.serializedJson").value(
                        org.hamcrest.Matchers.containsString("\"idCard\":\"310101************5678\"")))
                .andExpect(jsonPath("$.fieldCount").exists())
                .andExpect(jsonPath("$.outputBytes").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.templateName").value("user_action"))
                .andExpect(jsonPath("$.templateVersion").value("1.0.0"))
                .andExpect(jsonPath("$.version").value("1.0.0"));
    }

    @Test
    void testProcessMissingRequiredFieldError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("templateName", "user_action");
        requestJson.put("templateVersion", "1.0.0");
        requestJson.put("eventId", "evt-api-002");

        ObjectNode payload = requestJson.putObject("payload");
        payload.put("userId", "u20002");
        payload.put("action", "DELETE");

        mockMvc.perform(post("/api/auditlog/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MISSING_REQUIRED_FIELD"))
                .andExpect(jsonPath("$.missingField").value("userName"))
                .andExpect(jsonPath("$.errorMessage").exists())
                .andExpect(jsonPath("$.version").value("1.0.0"));
    }

    @Test
    void testProcessTemplateNotFoundError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("templateName", "nonexistent_template");
        requestJson.put("templateVersion", "1.0.0");
        requestJson.putObject("payload");

        mockMvc.perform(post("/api/auditlog/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TEMPLATE_NOT_FOUND"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testProcessNullTemplateNameError() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.putObject("payload");

        mockMvc.perform(post("/api/auditlog/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NULL_INPUT"));
    }

    @Test
    void testLoginEventApiSuccess() throws Exception {
        ObjectNode requestJson = objectMapper.createObjectNode();
        requestJson.put("templateName", "login_event");
        requestJson.put("templateVersion", "1.0.0");
        requestJson.put("eventId", "evt-login-api-001");
        requestJson.put("timestampMillis", 1715500800000L);

        ObjectNode payload = requestJson.putObject("payload");
        payload.put("userId", "u30001");
        payload.put("loginTime", 1715500800000L);
        payload.put("ipAddress", "192.168.100.1");
        payload.put("deviceId", "ios-device-xyz789");
        payload.put("success", true);

        mockMvc.perform(post("/api/auditlog/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(requestJson)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.serializedJson").value(
                        org.hamcrest.Matchers.containsString("\"userId\":\"u30001\"")))
                .andExpect(jsonPath("$.serializedJson").value(
                        org.hamcrest.Matchers.containsString("\"success\":true")))
                .andExpect(jsonPath("$.templateName").value("login_event"));
    }
}
