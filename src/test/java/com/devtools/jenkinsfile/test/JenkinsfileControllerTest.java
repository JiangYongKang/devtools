package com.devtools.jenkinsfile.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.jenkinsfile.JenkinsfileController;
import com.devtools.jenkinsfile.JenkinsfileService;

@WebMvcTest(JenkinsfileController.class)
@Import(JenkinsfileService.class)
class JenkinsfileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testParseSuccess() throws Exception {
        String requestBody = """
                {
                  "fileId": "test-001",
                  "jenkinsfile": "pipeline {\\n  agent any\\n  stages {\\n    stage('Build') {\\n      steps {\\n        echo 'Building'\\n      }\\n    }\\n  }\\n}"
                }
                """;
        mockMvc.perform(post("/api/jenkinsfile/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.fileId").value("test-001"))
                .andExpect(jsonPath("$.pipelineType").value("declarative"))
                .andExpect(jsonPath("$.totalStages").value(1))
                .andExpect(jsonPath("$.stageTree[0].stageName").value("Build"));
    }

    @Test
    void testParseWithParallel() throws Exception {
        String requestBody = """
                {
                  "fileId": "test-parallel",
                  "jenkinsfile": "pipeline {\\n  agent any\\n  stages {\\n    stage('Tests') {\\n      parallel {\\n        stage('Unit') { steps { echo 'unit' } }\\n        stage('Integration') { steps { echo 'integration' } }\\n      }\\n    }\\n  }\\n}"
                }
                """;
        mockMvc.perform(post("/api/jenkinsfile/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.parallelWitnesses").isArray())
                .andExpect(jsonPath("$.parallelWitnesses.length()").value(1))
                .andExpect(jsonPath("$.parallelWitnesses[0].depth").value(1));
    }

    @Test
    void testParseUnclosedBraces() throws Exception {
        String requestBody = """
                {
                  "fileId": "test-unclosed",
                  "jenkinsfile": "pipeline {\\n  agent any\\n  stages {\\n    stage('Build') {\\n      steps {"
                }
                """;
        mockMvc.perform(post("/api/jenkinsfile/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("PARSE_FAILURE"))
                .andExpect(jsonPath("$.lineNumber").exists());
    }

    @Test
    void testBatchWithPartialFailure() throws Exception {
        String requestBody = """
                {
                  "items": [
                    {
                      "fileId": "ok-1",
                      "jenkinsfile": "pipeline {\\n  agent any\\n  stages {\\n    stage('Build') { steps { echo 'ok' } }\\n  }\\n}"
                    },
                    {
                      "fileId": "bad",
                      "jenkinsfile": "pipeline { agent any stages {"
                    },
                    {
                      "fileId": "ok-2",
                      "jenkinsfile": "pipeline {\\n  agent any\\n  stages {\\n    stage('Test') { steps { echo 'ok2' } }\\n  }\\n}"
                    }
                  ]
                }
                """;
        mockMvc.perform(post("/api/jenkinsfile/parse/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(3))
                .andExpect(jsonPath("$.results[0].success").value(true))
                .andExpect(jsonPath("$.results[1]").isEmpty())
                .andExpect(jsonPath("$.results[2].success").value(true))
                .andExpect(jsonPath("$.partialFailures.length()").value(1))
                .andExpect(jsonPath("$.partialFailures[0].index").value(1))
                .andExpect(jsonPath("$.partialFailures[0].errorCode").value("PARSE_FAILURE"))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void testResponseStructureValidation() throws Exception {
        String requestBody = """
                {
                  "fileId": "struct-test",
                  "jenkinsfile": "pipeline {\\n  agent any\\n  stages {\\n    stage('Build') {\\n      steps {\\n        echo 'test'\\n      }\\n    }\\n  }\\n  post {\\n    always { echo 'done' }\\n  }\\n}"
                }
                """;
        mockMvc.perform(post("/api/jenkinsfile/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dslSubsetVersion").exists())
                .andExpect(jsonPath("$.parseRulesVersion").exists())
                .andExpect(jsonPath("$.stageTree").isArray())
                .andExpect(jsonPath("$.parallelWitnesses").isArray())
                .andExpect(jsonPath("$.agentPlaceholders").isArray())
                .andExpect(jsonPath("$.whenPlaceholders").isArray())
                .andExpect(jsonPath("$.postPlaceholders").isArray())
                .andExpect(jsonPath("$.diagnostics").isArray())
                .andExpect(jsonPath("$.totalStages").isNumber())
                .andExpect(jsonPath("$.maxParallelDepth").isNumber())
                .andExpect(jsonPath("$.totalSteps").isNumber())
                .andExpect(jsonPath("$.fileBytes").isNumber())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void testParseWithCredentials() throws Exception {
        String requestBody = """
                {
                  "fileId": "test-creds",
                  "jenkinsfile": "pipeline {\\n  agent any\\n  stages {\\n    stage('Deploy') {\\n      steps {\\n        withCredentials([string(credentialsId: 'secret-token')]) {\\n          sh 'deploy.sh'\\n        }\\n      }\\n    }\\n  }\\n}"
                }
                """;
        mockMvc.perform(post("/api/jenkinsfile/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diagnostics[0].code").value("CREDENTIALS_MASKED"))
                .andExpect(jsonPath("$.diagnostics[0].severity").value("INFO"));
    }

    @Test
    void testParseWithAgentBlock() throws Exception {
        String requestBody = """
                {
                  "fileId": "test-agent-block",
                  "jenkinsfile": "pipeline {\\n  agent {\\n    docker {\\n      image 'maven:3.8'\\n    }\\n  }\\n  stages {\\n    stage('Build') { steps { echo 'build' } }\\n  }\\n}"
                }
                """;
        mockMvc.perform(post("/api/jenkinsfile/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agentPlaceholders[0].agentType").value("block"));
    }

    @Test
    void testBatchAllSuccess() throws Exception {
        String requestBody = """
                {
                  "items": [
                    {
                      "fileId": "ok-1",
                      "jenkinsfile": "pipeline { agent any stages { stage('A') { steps { echo 'a' } } } }"
                    },
                    {
                      "fileId": "ok-2",
                      "jenkinsfile": "pipeline { agent any stages { stage('B') { steps { echo 'b' } } } }"
                    }
                  ]
                }
                """;
        mockMvc.perform(post("/api/jenkinsfile/parse/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.partialFailures.length()").value(0))
                .andExpect(jsonPath("$.success").value(true));
    }
}
