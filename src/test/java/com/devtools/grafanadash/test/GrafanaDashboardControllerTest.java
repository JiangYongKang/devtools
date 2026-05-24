package com.devtools.grafanadash.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.grafanadash.GrafanaDashboardController;
import com.devtools.grafanadash.GrafanaDashboardService;

@WebMvcTest(GrafanaDashboardController.class)
@Import(GrafanaDashboardService.class)
class GrafanaDashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testValidateSuccess() throws Exception {
        String requestBody = """
                {
                  "dashboardId": "test-001",
                  "dashboardJson": {
                    "title": "Test Dashboard",
                    "templating": {
                      "list": [
                        {
                          "name": "server",
                          "type": "query",
                          "multi": true,
                          "includeAll": true
                        }
                      ]
                    }
                  }
                }
                """;
        mockMvc.perform(post("/api/grafana-dash/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.dashboardId").value("test-001"))
                .andExpect(jsonPath("$.variableList.length()").value(1))
                .andExpect(jsonPath("$.variableList[0].variableName").value("server"))
                .andExpect(jsonPath("$.variableList[0].multiEnabled").value(true));
    }

    @Test
    void testValidateWithVariableConflict() throws Exception {
        String requestBody = """
                {
                  "dashboardId": "test-conflict",
                  "failOnVariableConflict": true,
                  "dashboardJson": {
                    "title": "Test Dashboard",
                    "templating": {
                      "list": [
                        { "name": "server", "type": "query" },
                        { "name": "server", "type": "custom" }
                      ]
                    }
                  }
                }
                """;
        mockMvc.perform(post("/api/grafana-dash/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("VARIABLE_CONFLICT"));
    }

    @Test
    void testValidateWithBuiltinVariable() throws Exception {
        String requestBody = """
                {
                  "dashboardId": "test-builtin",
                  "dashboardJson": {
                    "title": "Test Dashboard",
                    "panels": [
                      {
                        "id": 1,
                        "title": "Test Panel",
                        "type": "timeseries",
                        "targets": [
                          { "expr": "rate(metric[$__interval])" }
                        ]
                      }
                    ]
                  }
                }
                """;
        mockMvc.perform(post("/api/grafana-dash/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.querySummaryList[0].hasBuiltinVarSilent").value(true))
                .andExpect(jsonPath("$.querySummaryList[0].referencedVariables").isArray());
    }

    @Test
    void testValidateInvalidJson() throws Exception {
        String requestBody = """
                {
                  "dashboardId": "test-invalid",
                  "dashboardJson": "this is not valid json object"
                }
                """;
        mockMvc.perform(post("/api/grafana-dash/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_JSON"));
    }

    @Test
    void testValidateBatchWithPartialFailure() throws Exception {
        String requestBody = """
                {
                  "items": [
                    {
                      "dashboardId": "ok-1",
                      "dashboardJson": { "title": "Dashboard 1" }
                    },
                    {
                      "dashboardId": "bad-1",
                      "dashboardJson": "invalid"
                    },
                    {
                      "dashboardId": "ok-2",
                      "dashboardJson": { "title": "Dashboard 2" }
                    }
                  ]
                }
                """;
        mockMvc.perform(post("/api/grafana-dash/validate/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").doesNotExist())
                .andExpect(jsonPath("$.results[2].success").value(true))
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("INVALID_JSON"));
    }

    @Test
    void testResponseStructureValidation() throws Exception {
        String requestBody = """
                {
                  "dashboardId": "struct-test",
                  "dashboardJson": { "title": "Test" }
                }
                """;
        mockMvc.perform(post("/api/grafana-dash/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dashboardSchemaVersion").exists())
                .andExpect(jsonPath("$.validationRulesVersion").exists())
                .andExpect(jsonPath("$.variableList").isArray())
                .andExpect(jsonPath("$.querySummaryList").isArray())
                .andExpect(jsonPath("$.variableConflictWitnesses").isArray())
                .andExpect(jsonPath("$.schemaFailurePaths").isArray())
                .andExpect(jsonPath("$.diagnostics").isArray())
                .andExpect(jsonPath("$.truncated").isBoolean())
                .andExpect(jsonPath("$.success").isBoolean());
    }

    @Test
    void testValidateWithDatasourcePlaceholder() throws Exception {
        String requestBody = """
                {
                  "dashboardId": "test-ds",
                  "dashboardJson": {
                    "title": "Test Dashboard",
                    "panels": [
                      {
                        "id": 1,
                        "title": "Panel",
                        "type": "timeseries",
                        "datasource": "${datasource}",
                        "targets": [{ "expr": "up" }]
                      }
                    ]
                  }
                }
                """;
        mockMvc.perform(post("/api/grafana-dash/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.querySummaryList[0].hasDatasourcePlaceholder").value(true));
    }

    @Test
    void testDiagnosticsSeverityLevels() throws Exception {
        String requestBody = """
                {
                  "dashboardId": "test-severity",
                  "dashboardJson": {
                    "title": "Test Dashboard",
                    "panels": [
                      {
                        "id": 1,
                        "title": "Custom Panel",
                        "type": "unknown-panel-type",
                        "targets": []
                      }
                    ]
                  }
                }
                """;
        mockMvc.perform(post("/api/grafana-dash/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diagnostics[0].code").value("UNSUPPORTED_PANEL_TYPE"))
                .andExpect(jsonPath("$.diagnostics[0].severity").value("WARNING"));
    }
}
