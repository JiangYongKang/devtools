package com.devtools.k8smanifest.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.k8smanifest.K8sManifestController;
import com.devtools.k8smanifest.K8sManifestService;

@WebMvcTest(K8sManifestController.class)
@Import(K8sManifestService.class)
class K8sManifestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testValidateDeploymentSuccess() throws Exception {
        String requestBody = """
                {
                  "manifestId": "deploy-001",
                  "manifest": "apiVersion: apps/v1\\nkind: Deployment\\nmetadata:\\n  name: test-deploy\\nspec:\\n  replicas: 3\\n  selector:\\n    matchLabels:\\n      app: test\\n  template:\\n    metadata:\\n      labels:\\n        app: test\\n    spec:\\n      containers:\\n      - name: test\\n        image: nginx"
                }
                """;
        mockMvc.perform(post("/api/k8s-manifest/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.manifestId").value("deploy-001"))
                .andExpect(jsonPath("$.totalResources").value(1))
                .andExpect(jsonPath("$.resources[0].kind").value("Deployment"))
                .andExpect(jsonPath("$.resources[0].apiVersion").value("apps/v1"));
    }

    @Test
    void testValidateMissingRequiredField() throws Exception {
        String requestBody = """
                {
                  "manifestId": "missing-001",
                  "manifest": "apiVersion: apps/v1\\nkind: Deployment\\nmetadata:\\n  name: test-deploy\\nspec:\\n  selector:\\n    matchLabels:\\n      app: test"
                }
                """;
        mockMvc.perform(post("/api/k8s-manifest/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.totalDiagnostics").value(2))
                .andExpect(jsonPath("$.resources[0].diagnostics[?(@.code == 'MISSING_REQUIRED')]").exists())
                .andExpect(jsonPath("$.resources[0].diagnostics[0].path").exists())
                .andExpect(jsonPath("$.resources[0].diagnostics[0].severity").value("ERROR"));
    }

    @Test
    void testValidateUnknownKind() throws Exception {
        String requestBody = """
                {
                  "manifestId": "unknown-001",
                  "failOnUnknownKind": true,
                  "manifest": "apiVersion: custom.example.com/v1\\nkind: MyCustomResource\\nmetadata:\\n  name: test\\nspec:\\n  foo: bar"
                }
                """;
        mockMvc.perform(post("/api/k8s-manifest/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("KIND_UNKNOWN"))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void testValidateInvalidManifest() throws Exception {
        String requestBody = """
                {
                  "manifestId": "invalid-001",
                  "manifest": "this is not valid yaml content"
                }
                """;
        mockMvc.perform(post("/api/k8s-manifest/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_MANIFEST"));
    }

    @Test
    void testValidateMultiDocument() throws Exception {
        String manifest = """
                ---
                apiVersion: v1
                kind: Namespace
                metadata:
                  name: test-ns
                ---
                apiVersion: v1
                kind: ConfigMap
                metadata:
                  name: test-cm
                  namespace: test-ns
                """;
        String requestBody = String.format("""
                {
                  "manifestId": "multi-001",
                  "manifest": %s
                }
                """, escapeJson(manifest));

        mockMvc.perform(post("/api/k8s-manifest/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.totalResources").value(2))
                .andExpect(jsonPath("$.resources[0].kind").value("Namespace"))
                .andExpect(jsonPath("$.resources[1].kind").value("ConfigMap"));
    }

    @Test
    void testBatchWithPartialFailure() throws Exception {
        String requestBody = """
                {
                  "items": [
                    {
                      "manifestId": "ok-1",
                      "manifest": "apiVersion: v1\\nkind: ConfigMap\\nmetadata:\\n  name: cm-1"
                    },
                    {
                      "manifestId": "bad",
                      "manifest": "invalid yaml content"
                    },
                    {
                      "manifestId": "ok-2",
                      "manifest": "apiVersion: v1\\nkind: Namespace\\nmetadata:\\n  name: ns-2"
                    }
                  ]
                }
                """;
        mockMvc.perform(post("/api/k8s-manifest/validate/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.results[2].success").value(true))
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("INVALID_MANIFEST"))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void testResponseSchemaMetadata() throws Exception {
        String requestBody = """
                {
                  "manifestId": "schema-001",
                  "manifest": "apiVersion: v1\\nkind: ConfigMap\\nmetadata:\\n  name: test"
                }
                """;
        mockMvc.perform(post("/api/k8s-manifest/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schemaVersion").exists())
                .andExpect(jsonPath("$.schemaCompleteness").value("PLACEHOLDER"))
                .andExpect(jsonPath("$.schemaConfidence").value("LOW"))
                .andExpect(jsonPath("$.validationRulesVersion").exists())
                .andExpect(jsonPath("$.totalResources").isNumber())
                .andExpect(jsonPath("$.totalDiagnostics").isNumber());
    }

    @Test
    void testDiagnosticHasPathAndSeverity() throws Exception {
        String requestBody = """
                {
                  "manifestId": "diag-001",
                  "manifest": "apiVersion: apps/v1\\nkind: Deployment\\nmetadata:\\n  name: test\\nspec:\\n  selector:\\n    matchLabels:\\n      app: test"
                }
                """;
        mockMvc.perform(post("/api/k8s-manifest/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resources[0].diagnostics[0].path").exists())
                .andExpect(jsonPath("$.resources[0].diagnostics[0].severity").value("ERROR"))
                .andExpect(jsonPath("$.resources[0].diagnostics[0].code").exists())
                .andExpect(jsonPath("$.resources[0].diagnostics[0].message").exists())
                .andExpect(jsonPath("$.resources[0].diagnostics[0].missingField").exists());
    }

    private String escapeJson(String str) {
        return "\"" + str.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }
}
