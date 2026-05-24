package com.devtools.grafanadash.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.devtools.grafanadash.GrafanaDashboardException;
import com.devtools.grafanadash.GrafanaDashboardLimits;
import com.devtools.grafanadash.GrafanaDashboardParser;
import com.devtools.grafanadash.GrafanaDashboardService;

class GrafanaDashboardBoundaryTest {

    private final GrafanaDashboardService service = new GrafanaDashboardService();

    @Test
    void testEmptyDashboardJson() {
        GrafanaDashboardException ex = assertThrows(GrafanaDashboardException.class,
                () -> service.validate("test", "", true, true));
        assertEquals(GrafanaDashboardException.ErrorCode.INVALID_JSON, ex.getErrorCode());
    }

    @Test
    void testNullDashboardJson() {
        GrafanaDashboardException ex = assertThrows(GrafanaDashboardException.class,
                () -> service.validate("test", (String) null, true, true));
        assertEquals(GrafanaDashboardException.ErrorCode.INVALID_JSON, ex.getErrorCode());
    }

    @Test
    void testDashboardWithoutTitle() {
        String dashboardJson = """
                {
                  "panels": []
                }
                """;

        GrafanaDashboardException ex = assertThrows(GrafanaDashboardException.class,
                () -> service.validate("test", dashboardJson, true, true));
        assertEquals(GrafanaDashboardException.ErrorCode.SCHEMA_VALIDATION_FAILED, ex.getErrorCode());
    }

    @Test
    void testBatchSizeLimit() {
        var items = new java.util.ArrayList<com.devtools.grafanadash.GrafanaDashboardApiRequest>();
        for (int i = 0; i < GrafanaDashboardLimits.MAX_BATCH_ITEMS + 1; i++) {
            items.add(new com.devtools.grafanadash.GrafanaDashboardApiRequest(
                    "dash-" + i,
                    null,
                    null, null));
        }

        GrafanaDashboardException ex = assertThrows(GrafanaDashboardException.class,
                () -> service.validateBatch(items));
        assertEquals(GrafanaDashboardException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testBatchNull() {
        GrafanaDashboardException ex = assertThrows(GrafanaDashboardException.class,
                () -> service.validateBatch(null));
        assertEquals(GrafanaDashboardException.ErrorCode.INVALID_JSON, ex.getErrorCode());
    }

    @Test
    void testQueryTruncation() {
        String longQuery = "a".repeat(GrafanaDashboardLimits.MAX_QUERY_BYTES + 1000);
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "panels": [
                    {
                      "id": 1,
                      "title": "Panel 1",
                      "type": "timeseries",
                      "targets": [
                        { "expr": "%s" }
                      ]
                    }
                  ]
                }
                """.formatted(longQuery);

        var response = service.validate("test-trunc", dashboardJson, true, true);

        assertTrue(response.success());
        assertTrue(response.querySummaryList().get(0).queryTruncated());
        assertTrue(response.querySummaryList().get(0).queryTextTruncated().contains("[TRUNCATED]"));
        assertTrue(response.diagnostics().stream()
                .anyMatch(d -> "QUERY_TRUNCATED".equals(d.code())));
    }

    @Test
    void testVariablesTruncation() {
        StringBuilder variables = new StringBuilder();
        variables.append("[");
        for (int i = 0; i < GrafanaDashboardLimits.MAX_VARIABLES + 10; i++) {
            if (i > 0) variables.append(",");
            variables.append("{\"name\": \"var").append(i).append("\", \"type\": \"query\"}");
        }
        variables.append("]");

        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "templating": {
                    "list": %s
                  }
                }
                """.formatted(variables.toString());

        var response = service.validate("test-var-trunc", dashboardJson, false, true);

        assertTrue(response.truncated());
        assertEquals(GrafanaDashboardLimits.MAX_VARIABLES, response.variableList().size());
        assertTrue(response.diagnostics().stream()
                .anyMatch(d -> "VARIABLES_TRUNCATED".equals(d.code())));
    }

    @Test
    void testMultipleVariableConflicts() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "templating": {
                    "list": [
                      { "name": "server", "type": "query" },
                      { "name": "env", "type": "custom" },
                      { "name": "server", "type": "query" },
                      { "name": "env", "type": "query" }
                    ]
                  }
                }
                """;

        var response = service.validate("test-multi-conflict", dashboardJson, false, true);

        assertEquals(2, response.variableConflictWitnesses().size());
        assertEquals("env", response.variableConflictWitnesses().get(0).conflictVariableName());
        assertEquals("server", response.variableConflictWitnesses().get(1).conflictVariableName());
    }

    @Test
    void testDeterministicSorting() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "templating": {
                    "list": [
                      { "name": "zebra", "type": "query" },
                      { "name": "apple", "type": "custom" },
                      { "name": "apple", "type": "query" },
                      { "name": "zebra", "type": "query" }
                    ]
                  }
                }
                """;

        var r1 = service.validate("test-det-1", dashboardJson, false, true);
        var r2 = service.validate("test-det-2", dashboardJson, false, true);

        assertEquals(r1.variableConflictWitnesses().size(), r2.variableConflictWitnesses().size());
        assertEquals(r1.variableConflictWitnesses().get(0).conflictVariableName(),
                r2.variableConflictWitnesses().get(0).conflictVariableName());
        assertEquals(r1.variableList().size(), r2.variableList().size());
    }

    @Test
    void testQueryVarPrefixConstant() {
        assertEquals("$", GrafanaDashboardLimits.QUERY_VAR_PREFIX);
    }

    @Test
    void testBuiltinVarPrefixConstant() {
        assertEquals("$__", GrafanaDashboardLimits.BUILTIN_VAR_PREFIX);
    }

    @Test
    void testDatasourcePlaceholderConstant() {
        assertEquals("${datasource}", GrafanaDashboardLimits.DATASOURCE_PLACEHOLDER);
    }

    @Test
    void testParseOptionsDefaults() {
        var defaults = GrafanaDashboardParser.ParseOptions.defaults();
        assertNotNull(defaults);
        assertTrue(defaults.failOnVariableConflict());
        assertTrue(defaults.warnOnBuiltinVarSilent());
    }

    @Test
    void testQueryVarPrefixInQuery() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "panels": [
                    {
                      "id": 1,
                      "title": "Panel 1",
                      "type": "timeseries",
                      "targets": [
                        { "expr": "metric_total * $value" }
                      ]
                    }
                  ]
                }
                """;

        var response = service.validate("test-qp", dashboardJson, true, true);
        assertTrue(response.success());
        assertTrue(response.querySummaryList().get(0).referencedVariables().contains("value"));
    }

    @Test
    void testBuiltinVarPrefixInQuery() {
        String dashboardJson = """
                {
                  "title": "Test Dashboard",
                  "panels": [
                    {
                      "id": 1,
                      "title": "Panel 1",
                      "type": "timeseries",
                      "targets": [
                        { "expr": "rate(metric[$__interval])" }
                      ]
                    }
                  ]
                }
                """;

        var response = service.validate("test-bp", dashboardJson, true, true);
        assertTrue(response.success());
        assertTrue(response.querySummaryList().get(0).hasBuiltinVarSilent());
        assertTrue(response.querySummaryList().get(0).referencedVariables().contains("__interval"));
    }
}
