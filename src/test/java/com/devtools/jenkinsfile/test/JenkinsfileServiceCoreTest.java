package com.devtools.jenkinsfile.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.devtools.jenkinsfile.JenkinsfileException;
import com.devtools.jenkinsfile.JenkinsfileService;

class JenkinsfileServiceCoreTest {

    private final JenkinsfileService service = new JenkinsfileService();

    @Test
    void testParseSimpleDeclarativePipeline() {
        String jenkinsfile = """
                pipeline {
                    agent any
                    stages {
                        stage('Build') {
                            steps {
                                echo 'Building...'
                                sh 'make build'
                            }
                        }
                        stage('Test') {
                            steps {
                                echo 'Testing...'
                                sh 'make test'
                            }
                        }
                    }
                    post {
                        always {
                            echo 'Pipeline complete'
                        }
                    }
                }
                """;
        var result = service.parse("test-001", jenkinsfile, true);
        assertEquals("test-001", result.fileId());
        assertTrue(result.success());
        assertEquals("declarative", result.pipelineType());
        assertEquals(2, result.totalStages());
        assertFalse(result.stageTree().isEmpty());
        assertEquals("Build", result.stageTree().get(0).stageName());
        assertEquals(2, result.stageTree().get(0).stepCount());
    }

    @Test
    void testParseWithParallelStages() {
        String jenkinsfile = """
                pipeline {
                    agent any
                    stages {
                        stage('Parallel Tests') {
                            parallel {
                                stage('Unit Tests') {
                                    steps {
                                        echo 'Running unit tests'
                                        sh 'npm test'
                                    }
                                }
                                stage('Integration Tests') {
                                    steps {
                                        echo 'Running integration tests'
                                        sh 'npm run integration'
                                    }
                                }
                                stage('E2E Tests') {
                                    steps {
                                        echo 'Running E2E tests'
                                        sh 'npm run e2e'
                                    }
                                }
                            }
                        }
                    }
                }
                """;
        var result = service.parse("test-parallel", jenkinsfile, true);
        assertTrue(result.success());
        assertEquals(4, result.totalStages());
        assertFalse(result.parallelWitnesses().isEmpty());
        assertTrue(result.stageTree().get(0).hasParallel());
        assertEquals(3, result.parallelWitnesses().get(0).branchCount());
        assertEquals(1, result.maxParallelDepth());
    }

    @Test
    void testParseWithAgentPlaceholder() {
        String jenkinsfile = """
                pipeline {
                    agent {
                        docker {
                            image 'maven:3.8.6'
                        }
                    }
                    stages {
                        stage('Build') {
                            agent none
                            steps {
                                echo 'Building'
                            }
                        }
                    }
                }
                """;
        var result = service.parse("test-agent", jenkinsfile, true);
        assertTrue(result.success());
        assertFalse(result.agentPlaceholders().isEmpty());
        assertTrue(result.agentPlaceholders().stream()
                .anyMatch(a -> "block".equals(a.agentType())));
        assertTrue(result.agentPlaceholders().stream()
                .anyMatch(a -> "none".equals(a.agentType())));
    }

    @Test
    void testParseWithWhenPlaceholder() {
        String jenkinsfile = """
                pipeline {
                    agent any
                    stages {
                        stage('Deploy') {
                            when {
                                branch 'main'
                            }
                            steps {
                                echo 'Deploying...'
                            }
                        }
                    }
                }
                """;
        var result = service.parse("test-when", jenkinsfile, true);
        assertTrue(result.success());
        assertFalse(result.whenPlaceholders().isEmpty());
        assertTrue(result.stageTree().get(0).hasWhen());
    }

    @Test
    void testCredentialsMasking() {
        String jenkinsfile = """
                pipeline {
                    agent any
                    stages {
                        stage('Deploy with credentials') {
                            steps {
                                withCredentials([string(credentialsId: 'my-secret-token', variable: 'TOKEN')]) {
                                    sh 'deploy.sh'
                                }
                            }
                        }
                    }
                }
                """;
        var result = service.parse("test-creds", jenkinsfile, true);
        assertTrue(result.success());
        assertTrue(result.diagnostics().stream()
                .anyMatch(d -> "CREDENTIALS_MASKED".equals(d.code())));
    }

    @Test
    void testUnclosedBracesThrowsException() {
        String jenkinsfile = """
                pipeline {
                    agent any
                    stages {
                        stage('Build') {
                            steps {
                                echo 'Building'
                """;
        JenkinsfileException ex = assertThrows(JenkinsfileException.class, () ->
                service.parse("test-unclosed", jenkinsfile, true));
        assertEquals(JenkinsfileException.ErrorCode.PARSE_FAILURE, ex.getErrorCode());
        assertNotNull(ex.getLineNumber());
    }

    @Test
    void testEmptyJenkinsfileThrowsException() {
        JenkinsfileException ex = assertThrows(JenkinsfileException.class, () ->
                service.parse("test-empty", "", true));
        assertEquals(JenkinsfileException.ErrorCode.PARSE_FAILURE, ex.getErrorCode());
    }

    @Test
    void testNestedParallelStructure() {
        String jenkinsfile = """
                pipeline {
                    agent any
                    stages {
                        stage('Level1') {
                            parallel {
                                stage('BranchA') {
                                    parallel {
                                        stage('SubA1') {
                                            steps { echo 'SubA1' }
                                        }
                                        stage('SubA2') {
                                            steps { echo 'SubA2' }
                                        }
                                    }
                                }
                                stage('BranchB') {
                                    steps { echo 'BranchB' }
                                }
                            }
                        }
                    }
                }
                """;
        var result = service.parse("test-nested-parallel", jenkinsfile, true);
        assertTrue(result.success());
        assertTrue(result.maxParallelDepth() >= 2);
        assertEquals(2, result.parallelWitnesses().size());
    }

    @Test
    void testDeterministicParsing() {
        String jenkinsfile = """
                pipeline {
                    agent any
                    stages {
                        stage('Build') {
                            steps {
                                sh 'echo building'
                            }
                        }
                        stage('Test') {
                            steps {
                                sh 'echo testing'
                            }
                        }
                    }
                }
                """;
        var r1 = service.parse("det", jenkinsfile, true);
        var r2 = service.parse("det", jenkinsfile, true);
        assertEquals(r1.totalStages(), r2.totalStages());
        assertEquals(r1.totalSteps(), r2.totalSteps());
        assertEquals(r1.stageTree().size(), r2.stageTree().size());
    }

    @Test
    void testPostPlaceholderDetection() {
        String jenkinsfile = """
                pipeline {
                    agent any
                    stages {
                        stage('Build') {
                            steps { echo 'build' }
                        }
                    }
                    post {
                        success {
                            echo 'Success!'
                        }
                        failure {
                            echo 'Failed!'
                        }
                        always {
                            echo 'Cleanup'
                        }
                    }
                }
                """;
        var result = service.parse("test-post", jenkinsfile, true);
        assertTrue(result.success());
        assertFalse(result.postPlaceholders().isEmpty());
        assertTrue(result.postPlaceholders().stream()
                .anyMatch(p -> "success".equals(p.postType())));
        assertTrue(result.postPlaceholders().stream()
                .anyMatch(p -> "failure".equals(p.postType())));
        assertTrue(result.postPlaceholders().stream()
                .anyMatch(p -> "always".equals(p.postType())));
    }

    @Test
    void testScriptedPipelineWarning() {
        String jenkinsfile = """
                node {
                    stage('Build') {
                        echo 'Building'
                    }
                    stage('Test') {
                        echo 'Testing'
                    }
                }
                """;
        var result = service.parse("test-scripted", jenkinsfile, true);
        assertTrue(result.success());
        assertEquals("scripted", result.pipelineType());
        assertTrue(result.diagnostics().stream()
                .anyMatch(d -> "SCRIPTED_PIPELINE".equals(d.code())));
        assertTrue(result.diagnostics().stream()
                .anyMatch(d -> "WARNING".equals(d.severity())));
    }
}
