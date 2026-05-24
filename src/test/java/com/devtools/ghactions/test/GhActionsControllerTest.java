package com.devtools.ghactions.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.ghactions.GhActionsController;
import com.devtools.ghactions.GhActionsService;

@WebMvcTest(GhActionsController.class)
@Import(GhActionsService.class)
class GhActionsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testSummarizeSuccess() throws Exception {
        String requestBody = """
                {
                  "workflowId": "test-001",
                  "workflow": "name: build\\njobs:\\n  build:\\n    runs-on: ubuntu-latest\\n  test:\\n    needs: build\\n    runs-on: ubuntu-latest"
                }
                """;
        mockMvc.perform(post("/api/gh-actions/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.workflowId").value("test-001"))
                .andExpect(jsonPath("$.totalJobs").value(2))
                .andExpect(jsonPath("$.jobAdjacency.build").isArray())
                .andExpect(jsonPath("$.jobAdjacency.test[0]").value("build"))
                .andExpect(jsonPath("$.staticAnalysisDisclaimer").exists());
    }

    @Test
    void testSummarizeWithCycle() throws Exception {
        String requestBody = """
                {
                  "workflowId": "test-cycle",
                  "workflow": "name: cycle\\njobs:\\n  jobA:\\n    needs: jobB\\n    runs-on: u\\n  jobB:\\n    needs: jobA\\n    runs-on: u"
                }
                """;
        mockMvc.perform(post("/api/gh-actions/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.hasCycle").value(true))
                .andExpect(jsonPath("$.cycleWitnesses").isArray())
                .andExpect(jsonPath("$.cycleWitnesses[0].detectionMethod").value("DFS_THREE_COLOR"));
    }

    @Test
    void testSummarizeFailOnCycle() throws Exception {
        String requestBody = """
                {
                  "workflowId": "test-fail-cycle",
                  "failOnCycle": true,
                  "workflow": "name: cycle\\njobs:\\n  jobA:\\n    needs: jobB\\n  jobB:\\n    needs: jobA"
                }
                """;
        mockMvc.perform(post("/api/gh-actions/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NEEDS_CYCLE"));
    }

    @Test
    void testSummarizeInvalidYaml() throws Exception {
        String requestBody = """
                {
                  "workflowId": "test-invalid",
                  "workflow": "not: valid: yaml: :::"
                }
                """;
        mockMvc.perform(post("/api/gh-actions/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_YAML"));
    }

    @Test
    void testSummarizeWithUnknownJobRef() throws Exception {
        String requestBody = """
                {
                  "workflowId": "test-unknown",
                  "workflow": "name: test\\njobs:\\n  jobA:\\n    runs-on: u\\n  jobB:\\n    needs: [jobA, nope]\\n    runs-on: u"
                }
                """;
        mockMvc.perform(post("/api/gh-actions/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.hasUnknownJobRef").value(true))
                .andExpect(jsonPath("$.unknownJobRefs[0].sourceJob").value("jobB"))
                .andExpect(jsonPath("$.unknownJobRefs[0].refJobId").value("nope"));
    }

    @Test
    void testBatchWithPartialFailure() throws Exception {
        String requestBody = """
                {
                  "items": [
                    {
                      "workflowId": "ok-1",
                      "workflow": "name: t1\\njobs:\\n  build:\\n    runs-on: u"
                    },
                    {
                      "workflowId": "bad",
                      "workflow": "invalid: yaml: :::"
                    },
                    {
                      "workflowId": "ok-2",
                      "workflow": "name: t2\\njobs:\\n  test:\\n    needs: build\\n  build:\\n    runs-on: u"
                    }
                  ]
                }
                """;
        mockMvc.perform(post("/api/gh-actions/summarize/batch")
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
    void testResponseStructureValidation() throws Exception {
        String requestBody = """
                {
                  "workflowId": "struct-test",
                  "workflow": "name: t\\njobs:\\n  j:\\n    runs-on: u"
                }
                """;
        mockMvc.perform(post("/api/gh-actions/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actionsSubsetVersion").exists())
                .andExpect(jsonPath("$.summaryRulesVersion").exists())
                .andExpect(jsonPath("$.staticAnalysisDisclaimer").exists())
                .andExpect(jsonPath("$.totalJobs").isNumber())
                .andExpect(jsonPath("$.hasCycle").isBoolean())
                .andExpect(jsonPath("$.hasUnknownJobRef").isBoolean())
                .andExpect(jsonPath("$.hasReusableWorkflow").isBoolean())
                .andExpect(jsonPath("$.hasMatrix").isBoolean())
                .andExpect(jsonPath("$.jobAdjacency").exists())
                .andExpect(jsonPath("$.topologicalLevels").isArray())
                .andExpect(jsonPath("$.jobDetails").exists())
                .andExpect(jsonPath("$.cycleWitnesses").isArray())
                .andExpect(jsonPath("$.unknownJobRefs").isArray())
                .andExpect(jsonPath("$.reusableCalls").isArray())
                .andExpect(jsonPath("$.secretsMasked").isBoolean())
                .andExpect(jsonPath("$.workflowBytes").isNumber())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testSummarizeWithMatrix() throws Exception {
        String requestBody = """
                {
                  "workflowId": "test-matrix",
                  "workflow": "name: t\\njobs:\\n  build:\\n    runs-on: u\\n    strategy:\\n      matrix:\\n        os: [a, b, c]\\n        jdk: [8, 11]"
                }
                """;
        mockMvc.perform(post("/api/gh-actions/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.hasMatrix").value(true))
                .andExpect(jsonPath("$.jobDetails.build.hasMatrix").value(true))
                .andExpect(jsonPath("$.jobDetails.build.matrixExpansionCount").value(6));
    }

    @Test
    void testSummarizeWithReusableCall() throws Exception {
        String requestBody = """
                {
                  "workflowId": "test-reusable",
                  "workflow": "name: t\\njobs:\\n  call:\\n    uses: octo/rep/.github/workflows/wf.yml@v1"
                }
                """;
        mockMvc.perform(post("/api/gh-actions/summarize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.hasReusableWorkflow").value(true))
                .andExpect(jsonPath("$.jobDetails.call.isReusableCall").value(true));
    }

    @Test
    void testBatchAllSuccess() throws Exception {
        String requestBody = """
                {
                  "items": [
                    {
                      "workflowId": "ok-1",
                      "workflow": "name: t1\\njobs:\\n  j1:\\n    runs-on: u"
                    },
                    {
                      "workflowId": "ok-2",
                      "workflow": "name: t2\\njobs:\\n  j2:\\n    runs-on: u"
                    }
                  ]
                }
                """;
        mockMvc.perform(post("/api/gh-actions/summarize/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1].success").value(true))
                .andExpect(jsonPath("$.partialFailures.length()").value(0))
                .andExpect(jsonPath("$.success").value(true));
    }
}
