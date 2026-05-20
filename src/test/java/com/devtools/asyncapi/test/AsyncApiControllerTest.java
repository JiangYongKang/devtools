package com.devtools.asyncapi.test;

import com.devtools.asyncapi.AsyncApiController;
import com.devtools.asyncapi.AsyncApiParserService;
import com.devtools.asyncapi.dto.AsyncApiAnalyzeRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AsyncApiController.class)
@Import(AsyncApiParserService.class)
public class AsyncApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    public void testAnalyzeEndpointSuccess() throws Exception {
        String yamlContent = "asyncapi: '2.5.0'\n" +
                "info:\n" +
                "  title: Test API\n" +
                "  version: '1.0.0'\n" +
                "channels:\n" +
                "  sensor/data:\n" +
                "    publish:\n" +
                "      operationId: publishSensorData\n" +
                "      bindings:\n" +
                "        mqtt:\n" +
                "          qos: '1'\n" +
                "      message:\n" +
                "        name: SensorData\n" +
                "        payload:\n" +
                "          type: object";

        AsyncApiAnalyzeRequest request = new AsyncApiAnalyzeRequest();
        request.setContent(yamlContent);
        request.setFormat("yaml");

        mockMvc.perform(post("/api/asyncapi/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asyncapiVersion").value("2.5.0"))
                .andExpect(jsonPath("$.documentTitle").value("Test API"))
                .andExpect(jsonPath("$.channelCount").value(1))
                .andExpect(jsonPath("$.operationCount").value(1))
                .andExpect(jsonPath("$.messageCount").value(1))
                .andExpect(jsonPath("$.channelSummaries").isArray())
                .andExpect(jsonPath("$.conflicts").isArray())
                .andExpect(jsonPath("$.issues").isArray());
    }

    @Test
    public void testAnalyzeEndpointWithRefError() throws Exception {
        String yamlContent = "asyncapi: '2.5.0'\n" +
                "info:\n" +
                "  title: Test API\n" +
                "  version: '1.0.0'\n" +
                "channels:\n" +
                "  sensor/data:\n" +
                "    publish:\n" +
                "      operationId: publishSensorData\n" +
                "      message:\n" +
                "        name: SensorData\n" +
                "        payload:\n" +
                "          $ref: '#/components/schemas/NonExistentSchema'";

        AsyncApiAnalyzeRequest request = new AsyncApiAnalyzeRequest();
        request.setContent(yamlContent);
        request.setFormat("yaml");

        mockMvc.perform(post("/api/asyncapi/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unresolvedRefCount").value(1))
                .andExpect(jsonPath("$.issues[0].code").value("UNRESOLVED_REF"));
    }

    @Test
    public void testAnalyzeEndpointWithDirectionConflict() throws Exception {
        String yamlContent = "asyncapi: '2.5.0'\n" +
                "info:\n" +
                "  title: Test API\n" +
                "  version: '1.0.0'\n" +
                "channels:\n" +
                "  sensor/data:\n" +
                "    publish:\n" +
                "      operationId: publishSensorData\n" +
                "      message:\n" +
                "        name: SensorData\n" +
                "        payload:\n" +
                "          type: object\n" +
                "    subscribe:\n" +
                "      operationId: subscribeSensorData\n" +
                "      message:\n" +
                "        name: Command\n" +
                "        payload:\n" +
                "          type: object";

        AsyncApiAnalyzeRequest request = new AsyncApiAnalyzeRequest();
        request.setContent(yamlContent);
        request.setFormat("yaml");

        mockMvc.perform(post("/api/asyncapi/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflicts[0].conflictType").value("OPERATION_DIRECTION_CONFLICT"));
    }

    @Test
    public void testBatchAnalyzeEndpointPartialFailure() throws Exception {
        String goodContent = "asyncapi: '2.5.0'\n" +
                "info:\n" +
                "  title: Good API\n" +
                "  version: '1.0.0'\n" +
                "channels:\n" +
                "  sensor/data:\n" +
                "    publish:\n" +
                "      operationId: publishSensorData\n" +
                "      message:\n" +
                "        name: SensorData\n" +
                "        payload:\n" +
                "          type: object";

        String badContent = "invalid yaml content {}";

        String batchRequest = "{\"documents\": [" +
                "{\"content\": \"" + escapeJson(goodContent) + "\", \"format\": \"yaml\"}," +
                "{\"content\": \"" + escapeJson(badContent) + "\", \"format\": \"yaml\"}," +
                "{\"content\": \"" + escapeJson(goodContent) + "\", \"format\": \"yaml\"}" +
                "], \"failFast\": false}";

        mockMvc.perform(post("/api/asyncapi/batch/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(batchRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results").isArray())
                .andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath("$.hasErrors").value(true))
                .andExpect(jsonPath("$.successCount").value(2))
                .andExpect(jsonPath("$.errorCount").value(1));
    }

    @Test
    public void testAnalyzeEndpointEmptyInput() throws Exception {
        AsyncApiAnalyzeRequest request = new AsyncApiAnalyzeRequest();
        request.setContent("");
        request.setFormat("yaml");

        mockMvc.perform(post("/api/asyncapi/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_INPUT"));
    }

    private String escapeJson(String str) {
        return str.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }
}
