package com.devtools.openapifmt.test;

import com.devtools.openapifmt.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OpenApiFormatController.class)
class OpenApiFormatControllerTest {

    @TestConfiguration
    static class TestConfig {
        @Bean
        public OpenApiFormatService formatService() {
            return new OpenApiFormatService();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testValidateEndpointSuccess() throws Exception {
        String requestBody = """
                {
                  "documents": [
                    "{\\"openapi\\": \\"3.0.0\\", \\"info\\": {\\"title\\": \\"Test API\\", \\"version\\": \\"1.0.0\\"}, \\"paths\\": {\\"/users\\": {\\"get\\": {\\"operationId\\": \\"getUsers\\"}}}}"
                  ]
                }
                """;

        mockMvc.perform(post("/api/openapifmt/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.version").value("openapifmt-v1.0"))
                .andExpect(jsonPath("$.formattedDocument").exists());
    }

    @Test
    void testValidateEndpointWithInvalidJson() throws Exception {
        String requestBody = """
                {
                  "documents": [
                    "{ invalid json }"
                  ]
                }
                """;

        mockMvc.perform(post("/api/openapifmt/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.syntaxErrors").isArray());
    }

    @Test
    void testValidateEndpointWithSemanticWarnings() throws Exception {
        String requestBody = """
                {
                  "documents": [
                    "{\\"openapi\\": \\"3.0.0\\", \\"info\\": {\\"title\\": \\"Test API\\", \\"version\\": \\"1.0.0\\"}, \\"paths\\": {\\"/users\\": {\\"get\\": {\\"responses\\": {\\"200\\": {\\"description\\": \\"OK\\"}}}}}}"
                  ]
                }
                """;

        mockMvc.perform(post("/api/openapifmt/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.semanticWarnings").isArray())
                .andExpect(jsonPath("$.semanticWarnings.length()").value(greaterThan(0)));
    }

    @Test
    void testConfigEndpoint() throws Exception {
        mockMvc.perform(get("/api/openapifmt/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxPathDepth").value(10))
                .andExpect(jsonPath("$.maxSchemaNodes").value(1000))
                .andExpect(jsonPath("$.maxPaths").value(100))
                .andExpect(jsonPath("$.maxBatchFiles").value(50))
                .andExpect(jsonPath("$.maxRefDepth").value(20))
                .andExpect(jsonPath("$.supportedVersion").value("3.0"))
                .andExpect(jsonPath("$.toolVersion").value("openapifmt-v1.0"));
    }

    @Test
    void testBatchValidation() throws Exception {
        String requestBody = """
                {
                  "documents": [
                    "{\\"openapi\\": \\"3.0.0\\", \\"info\\": {\\"title\\": \\"API 1\\", \\"version\\": \\"1.0.0\\"}}",
                    "{\\"openapi\\": \\"3.0.0\\", \\"info\\": {\\"title\\": \\"API 2\\", \\"version\\": \\"1.0.0\\"}}"
                  ],
                  "options": {
                    "mergeDocuments": true
                  }
                }
                """;

        mockMvc.perform(post("/api/openapifmt/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.formattedDocuments").isArray())
                .andExpect(jsonPath("$.formattedDocuments.length()").value(2));
    }

    @Test
    void testYamlOutputOption() throws Exception {
        String requestBody = """
                {
                  "documents": [
                    "{\\"openapi\\": \\"3.0.0\\", \\"info\\": {\\"title\\": \\"Test API\\", \\"version\\": \\"1.0.0\\"}}"
                  ],
                  "options": {
                    "outputFormat": "yaml",
                    "indentSize": 2
                  }
                }
                """;

        mockMvc.perform(post("/api/openapifmt/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.formattedDocument").exists());
    }
}
