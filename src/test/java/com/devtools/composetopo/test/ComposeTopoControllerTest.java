package com.devtools.composetopo.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.composetopo.ComposeTopoController;
import com.devtools.composetopo.ComposeTopoService;

@WebMvcTest(ComposeTopoController.class)
@Import(ComposeTopoService.class)
class ComposeTopoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testAnalyzeChainDependency() throws Exception {
        String yaml = """
                services:
                  db:
                    image: postgres
                  cache:
                    image: redis
                    depends_on:
                      - db
                  app:
                    image: myapp
                    depends_on:
                      - cache
                """;
        String requestBody = String.format("""
                {
                  "composeId": "chain-test",
                  "composeYaml": %s
                }
                """, escapeJson(yaml));
        mockMvc.perform(post("/api/compose-topo/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.composeId").value("chain-test"))
                .andExpect(jsonPath("$.serviceCount").value(3))
                .andExpect(jsonPath("$.hasCycle").value(false))
                .andExpect(jsonPath("$.adjacencyList.db").isArray())
                .andExpect(jsonPath("$.layeredStartupOrder.length()").value(3));
    }

    @Test
    void testAnalyzeWithCycleDetected() throws Exception {
        String yaml = """
                services:
                  a:
                    depends_on: ["b"]
                  b:
                    depends_on: ["c"]
                  c:
                    depends_on: ["a"]
                """;
        String requestBody = String.format("""
                {
                  "composeId": "cycle-test",
                  "composeYaml": %s
                }
                """, escapeJson(yaml));
        mockMvc.perform(post("/api/compose-topo/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CYCLE_DETECTED"));
    }

    @Test
    void testAnalyzeWithUnknownServiceRef() throws Exception {
        String yaml = """
                services:
                  app:
                    depends_on:
                      - nonexistent
                """;
        String requestBody = String.format("""
                {
                  "composeId": "unknown-test",
                  "composeYaml": %s
                }
                """, escapeJson(yaml));
        mockMvc.perform(post("/api/compose-topo/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.unknownServiceRefs.length()").value(1))
                .andExpect(jsonPath("$.unknownServiceRefs[0].fromService").value("app"))
                .andExpect(jsonPath("$.unknownServiceRefs[0].refService").value("nonexistent"));
    }

    @Test
    void testAnalyzeEmptyServices() throws Exception {
        String yaml = """
                version: '3.8'
                """;
        String requestBody = String.format("""
                {
                  "composeId": "empty-test",
                  "composeYaml": %s
                }
                """, escapeJson(yaml));
        mockMvc.perform(post("/api/compose-topo/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.isEmptyServices").value(true))
                .andExpect(jsonPath("$.serviceCount").value(0));
    }

    @Test
    void testBatchWithPartialFailure() throws Exception {
        String goodYaml = "services:\n  a:\n    image: busybox";
        String badYaml = "- this is a list\n- not a map";
        String requestBody = String.format("""
                {
                  "items": [
                    { "composeId": "ok-1", "composeYaml": %s },
                    { "composeId": "bad", "composeYaml": %s },
                    { "composeId": "ok-2", "composeYaml": %s }
                  ]
                }
                """, escapeJson(goodYaml), escapeJson(badYaml), escapeJson(goodYaml));
        mockMvc.perform(post("/api/compose-topo/analyze/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.results[2].success").value(true))
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("INVALID_YAML"))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void testAnalyzeWithProfilesPlaceholder() throws Exception {
        String yaml = """
                services:
                  app:
                    profiles: ["dev", "debug"]
                    image: myapp
                  db:
                    image: postgres
                """;
        String requestBody = String.format("""
                {
                  "composeId": "profiles-test",
                  "composeYaml": %s
                }
                """, escapeJson(yaml));
        mockMvc.perform(post("/api/compose-topo/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.profilesPlaceholders.app.length()").value(2));
    }

    @Test
    void testAnalyzeWithExtendsPlaceholder() throws Exception {
        String yaml = """
                services:
                  base:
                    image: busybox
                  app:
                    extends: base
                """;
        String requestBody = String.format("""
                {
                  "composeId": "extends-test",
                  "composeYaml": %s
                }
                """, escapeJson(yaml));
        mockMvc.perform(post("/api/compose-topo/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.linksExtendsPlaceholders[0]").value("app"));
    }

    @Test
    void testAnalyzeWithHealthcheckPlaceholder() throws Exception {
        String yaml = """
                services:
                  web:
                    image: nginx
                    healthcheck:
                      test: ["CMD", "curl", "-f", "http://localhost"]
                """;
        String requestBody = String.format("""
                {
                  "composeId": "healthcheck-test",
                  "composeYaml": %s
                }
                """, escapeJson(yaml));
        mockMvc.perform(post("/api/compose-topo/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.healthcheckPlaceholders[0]").value("web"));
    }

    @Test
    void testAnalyzeWithExternalNetwork() throws Exception {
        String yaml = """
                services:
                  app:
                    image: myapp
                networks:
                  external-net:
                    external: true
                  internal-net:
                    driver: bridge
                """;
        String requestBody = String.format("""
                {
                  "composeId": "external-net-test",
                  "composeYaml": %s
                }
                """, escapeJson(yaml));
        mockMvc.perform(post("/api/compose-topo/analyze")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.externalNetworks[0]").value("external-net"));
    }

    private String escapeJson(String str) {
        return "\"" + str.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t") + "\"";
    }
}
