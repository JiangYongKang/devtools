package com.devtools.helmvalues.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.helmvalues.HelmValuesController;
import com.devtools.helmvalues.HelmValuesService;

@WebMvcTest(HelmValuesController.class)
@Import(HelmValuesService.class)
class HelmValuesControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testMergeSuccess() throws Exception {
        String requestBody = """
                {
                  "mergeId": "test-001",
                  "baseValues": "replicaCount: 1\\nimage:\\n  repository: nginx",
                  "overlayValues": "replicaCount: 3\\nimage:\\n  tag: latest",
                  "arrayMergeStrategy": "REPLACE"
                }
                """;
        mockMvc.perform(post("/api/helm-values/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.mergeId").value("test-001"))
                .andExpect(jsonPath("$.mergedValues").exists())
                .andExpect(jsonPath("$.diffHunks").isArray());
    }

    @Test
    void testMergeWithTypeConflict() throws Exception {
        String requestBody = """
                {
                  "mergeId": "test-conflict",
                  "baseValues": "enabled: true",
                  "overlayValues": "enabled: \\"yes\\"",
                  "failOnTypeConflict": true
                }
                """;
        mockMvc.perform(post("/api/helm-values/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("TYPE_CONFLICT"))
                .andExpect(jsonPath("$.keyPath").value("enabled"));
    }

    @Test
    void testMergeWithEmptyOverlay() throws Exception {
        String requestBody = """
                {
                  "mergeId": "test-empty",
                  "baseValues": "replicaCount: 1",
                  "overlayValues": ""
                }
                """;
        mockMvc.perform(post("/api/helm-values/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.emptyOverlayCode").value("EMPTY_OVERLAY"));
    }

    @Test
    void testBatchWithPartialFailure() throws Exception {
        String requestBody = """
                {
                  "items": [
                    {
                      "mergeId": "ok-1",
                      "baseValues": "replicaCount: 1",
                      "overlayValues": "replicaCount: 2"
                    },
                    {
                      "mergeId": "bad",
                      "baseValues": "enabled: true",
                      "overlayValues": "enabled: \\"yes\\"",
                      "failOnTypeConflict": true
                    },
                    {
                      "mergeId": "ok-2",
                      "baseValues": "image: {repository: nginx}",
                      "overlayValues": "image: {tag: latest}"
                    }
                  ]
                }
                """;
        mockMvc.perform(post("/api/helm-values/merge/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.results[2].success").value(true))
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("TYPE_CONFLICT"))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void testInvalidYaml() throws Exception {
        String requestBody = """
                {
                  "mergeId": "test-invalid",
                  "baseValues": "this is: not: valid: yaml",
                  "overlayValues": "key: value"
                }
                """;
        mockMvc.perform(post("/api/helm-values/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_YAML"));
    }

    @Test
    void testResponseStructureValidation() throws Exception {
        String requestBody = """
                {
                  "mergeId": "struct-test",
                  "baseValues": "replicaCount: 1",
                  "overlayValues": "replicaCount: 2"
                }
                """;
        mockMvc.perform(post("/api/helm-values/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mergeId").exists())
                .andExpect(jsonPath("$.mergeRulesVersion").exists())
                .andExpect(jsonPath("$.mergedValues").exists())
                .andExpect(jsonPath("$.conflictWitnesses").isArray())
                .andExpect(jsonPath("$.diffHunks").isArray())
                .andExpect(jsonPath("$.mergeStats").exists())
                .andExpect(jsonPath("$.truncatedPaths").isArray())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testArrayMergeStrategy() throws Exception {
        String requestBody = """
                {
                  "mergeId": "test-array-strategy",
                  "baseValues": "imagePullSecrets:\\n  - name: sec1",
                  "overlayValues": "imagePullSecrets:\\n  - name: sec2",
                  "arrayMergeStrategy": "MERGE_APPEND"
                }
                """;
        mockMvc.perform(post("/api/helm-values/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.diffHunks[*].arrayChangeType").value(org.hamcrest.Matchers.hasItem("APPEND")));
    }
}
