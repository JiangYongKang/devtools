package com.devtools.grafanadash.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.devtools.grafanadash.GrafanaDashboardException;
import com.devtools.grafanadash.GrafanaDashboardService;

class GrafanaDashboardServiceTest {

    private final GrafanaDashboardService service = new GrafanaDashboardService();

    @Test
    void testValidateSuccessWithVariables() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "templating": {
                    "list": [
                      {
                        "name": "server",
                        "type": "query",
                        "multi": true,
                        "includeAll": true,
                        "query": "label_values(server)"
                      },
                      {
                        "name": "env",
                        "type": "custom",
                        "multi": false,
                        "includeAll": false
                      }
                    ]
                  }
                }
                """;

        var response = service.validate("test-001", dashboardJson, true, true);

        assertEquals("test-001", response.dashboardId());
        assertTrue(response.success());
        assertEquals(2, response.variableList().size());
        assertEquals("server", response.variableList().get(0).variableName());
        assertEquals("USER", response.variableList().get(0).variableCategory());
        assertTrue(response.variableList().get(0).multiEnabled());
        assertTrue(response.variableList().get(0).includeAllEnabled());
        assertEquals("env", response.variableList().get(1).variableName());
        assertFalse(response.variableList().get(1).multiEnabled());
        assertFalse(response.variableList().get(1).includeAllEnabled());
    }

    @Test
    void testValidateWithQuerySummaries() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "panels": [
                    {
                      "id": 1,
                      "title": "CPU Usage",
                      "type": "timeseries",
                      "datasource": { "type": "prometheus", "uid": "prom1" },
                      "targets": [
                        {
                          "expr": "rate(cpu_usage{$server}[5m])"
                        }
                      ]
                    }
                  ]
                }
                """;

        var response = service.validate("test-002", dashboardJson, true, true);

        assertTrue(response.success());
        assertEquals(1, response.querySummaryList().size());
        assertEquals("1", response.querySummaryList().get(0).panelId());
        assertEquals("CPU Usage", response.querySummaryList().get(0).panelTitle());
        assertEquals("timeseries", response.querySummaryList().get(0).panelType());
        assertFalse(response.querySummaryList().get(0).hasDatasourcePlaceholder());
        assertTrue(response.querySummaryList().get(0).referencedVariables().contains("server"));
    }

    @Test
    void testValidateWithBuiltinVariableInQuery() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "panels": [
                    {
                      "id": 1,
                      "title": "Request Rate",
                      "type": "timeseries",
                      "targets": [
                        {
                          "expr": "rate(requests_total[$__interval])"
                        }
                      ]
                    }
                  ]
                }
                """;

        var response = service.validate("test-003", dashboardJson, true, true);

        assertTrue(response.success());
        assertEquals(1, response.querySummaryList().size());
        assertTrue(response.querySummaryList().get(0).hasBuiltinVarSilent());
        assertTrue(response.querySummaryList().get(0).referencedVariables().contains("__interval"));
    }

    @Test
    void testValidateWithVariableConflict() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "templating": {
                    "list": [
                      {
                        "name": "server",
                        "type": "query"
                      },
                      {
                        "name": "server",
                        "type": "custom"
                      }
                    ]
                  }
                }
                """;

        GrafanaDashboardException ex = assertThrows(GrafanaDashboardException.class,
                () -> service.validate("test-conflict", dashboardJson, true, true));

        assertEquals(GrafanaDashboardException.ErrorCode.VARIABLE_CONFLICT, ex.getErrorCode());
    }

    @Test
    void testValidateWithVariableConflictDisabled() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "templating": {
                    "list": [
                      {
                        "name": "server",
                        "type": "query"
                      },
                      {
                        "name": "server",
                        "type": "custom"
                      }
                    ]
                  }
                }
                """;

        var response = service.validate("test-conflict-ok", dashboardJson, false, true);

        assertFalse(response.success());
        assertEquals(1, response.variableConflictWitnesses().size());
        assertEquals("server", response.variableConflictWitnesses().get(0).conflictVariableName());
        assertEquals(2, response.variableConflictWitnesses().get(0).conflictVariablePaths().size());
    }

    @Test
    void testValidateWithDatasourcePlaceholder() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "panels": [
                    {
                      "id": 1,
                      "title": "Panel 1",
                      "type": "timeseries",
                      "datasource": "${datasource}",
                      "targets": [
                        { "expr": "up" }
                      ]
                    }
                  ]
                }
                """;

        var response = service.validate("test-ds", dashboardJson, true, true);

        assertTrue(response.success());
        assertTrue(response.querySummaryList().get(0).hasDatasourcePlaceholder());
    }

    @Test
    void testValidateBatchPartialFailure() {
        var r1 = service.validate("ok-1", "{ \"title\": \"Dashboard 1\" }", true, true);
        var r2 = assertThrows(GrafanaDashboardException.class,
                () -> service.validate("bad-1", "invalid json", true, true));
        var r3 = service.validate("ok-2", "{ \"title\": \"Dashboard 3\" }", true, true);

        assertNotNull(r1);
        assertTrue(r1.success());
        assertEquals(GrafanaDashboardException.ErrorCode.INVALID_JSON, r2.getErrorCode());
        assertNotNull(r3);
        assertTrue(r3.success());
    }

    @Test
    void testValidateWithUnsupportedPanelType() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "panels": [
                    {
                      "id": 1,
                      "title": "Custom Panel",
                      "type": "unknown-custom-type",
                      "targets": []
                    }
                  ]
                }
                """;

        var response = service.validate("test-unsupported", dashboardJson, true, true);

        assertTrue(response.success());
        assertTrue(response.diagnostics().stream()
                .anyMatch(d -> "UNSUPPORTED_PANEL_TYPE".equals(d.code())));
        assertTrue(response.diagnostics().stream()
                .anyMatch(d -> "WARNING".equals(d.severity())));
    }
}
