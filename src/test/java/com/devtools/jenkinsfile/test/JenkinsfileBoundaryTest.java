package com.devtools.jenkinsfile.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.jenkinsfile.JenkinsfileApiRequest;
import com.devtools.jenkinsfile.JenkinsfileException;
import com.devtools.jenkinsfile.JenkinsfileLimits;
import com.devtools.jenkinsfile.JenkinsfileService;

class JenkinsfileBoundaryTest {

    private final JenkinsfileService service = new JenkinsfileService();

    @Test
    void testParallelDepthExceeded() {
        StringBuilder jenkinsfile = new StringBuilder();
        jenkinsfile.append("pipeline {\n  agent any\n  stages {\n");
        for (int i = 0; i < JenkinsfileLimits.MAX_PARALLEL_DEPTH + 2; i++) {
            jenkinsfile.append("    stage('Level").append(i).append("') {\n");
            jenkinsfile.append("      parallel {\n");
            jenkinsfile.append("        stage('BranchA') {\n");
        }
        for (int i = 0; i < JenkinsfileLimits.MAX_PARALLEL_DEPTH + 2; i++) {
            jenkinsfile.append("          steps { echo 'test' }\n");
            jenkinsfile.append("        }\n");
            jenkinsfile.append("      }\n");
            jenkinsfile.append("    }\n");
        }
        jenkinsfile.append("  }\n}\n");

        JenkinsfileException ex = assertThrows(JenkinsfileException.class, () ->
                service.parse("test-deep-parallel", jenkinsfile.toString(), true));
        assertEquals(JenkinsfileException.ErrorCode.PARALLEL_DEPTH_EXCEEDED, ex.getErrorCode());
    }

    @Test
    void testFileSizeRejected() {
        StringBuilder largeFile = new StringBuilder();
        largeFile.append("pipeline {\n  agent any\n  stages {\n");
        while (largeFile.length() < JenkinsfileLimits.MAX_FILE_BYTES + 1000) {
            largeFile.append("    stage('Test")
                    .append(largeFile.length())
                    .append("') { steps { echo 'test' } }\n");
        }
        largeFile.append("  }\n}\n");

        JenkinsfileException ex = assertThrows(JenkinsfileException.class, () ->
                service.parse("test-large", largeFile.toString(), true));
        assertEquals(JenkinsfileException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testBatchSizeRejected() {
        List<JenkinsfileApiRequest> items = new ArrayList<>();
        String simplePipeline = "pipeline { agent any stages { stage('A') { steps { echo 'a' } } } }";
        for (int i = 0; i < JenkinsfileLimits.MAX_BATCH_ITEMS + 1; i++) {
            items.add(new JenkinsfileApiRequest("item-" + i, simplePipeline, true));
        }

        JenkinsfileException ex = assertThrows(JenkinsfileException.class, () ->
                service.parseBatch(items));
        assertEquals(JenkinsfileException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testExtraClosingBrace() {
        String jenkinsfile = """
                pipeline {
                    agent any
                    stages {
                        stage('Build') {
                            steps {
                                echo 'test'
                            }
                        }
                    }
                }
                }
                """;
        JenkinsfileException ex = assertThrows(JenkinsfileException.class, () ->
                service.parse("test-extra-brace", jenkinsfile, true));
        assertEquals(JenkinsfileException.ErrorCode.PARSE_FAILURE, ex.getErrorCode());
    }

    @Test
    void testSeverityLevelsDistinct() {
        String jenkinsfile = """
                node {
                    stage('Build') {
                        withCredentials([string(credentialsId: 'secret', variable: 'TOKEN')]) {
                            sh 'build.sh'
                        }
                    }
                }
                """;
        var result = service.parse("test-severity", jenkinsfile, true);
        long warningCount = result.diagnostics().stream()
                .filter(d -> "WARNING".equals(d.severity()))
                .count();
        long infoCount = result.diagnostics().stream()
                .filter(d -> "INFO".equals(d.severity()))
                .count();
        assertEquals(1, warningCount);
        assertEquals(1, infoCount);
    }

    @Test
    void testBatchPartialFailureMultiple() {
        List<JenkinsfileApiRequest> items = new ArrayList<>();
        String goodPipeline = "pipeline { agent any stages { stage('A') { steps { echo 'ok' } } } }";
        String badPipeline1 = "pipeline { agent any stages {";
        String badPipeline2 = "pipeline { agent any stages { stage('B') { steps {";
        items.add(new JenkinsfileApiRequest("ok-1", goodPipeline, true));
        items.add(new JenkinsfileApiRequest("bad-1", badPipeline1, true));
        items.add(new JenkinsfileApiRequest("ok-2", goodPipeline, true));
        items.add(new JenkinsfileApiRequest("bad-2", badPipeline2, true));
        items.add(new JenkinsfileApiRequest("ok-3", goodPipeline, true));

        var result = service.parseBatch(items);
        assertEquals(5, result.results().size());
        assertEquals(2, result.partialFailures().size());
        assertEquals(1, result.partialFailures().get(0).index());
        assertEquals(3, result.partialFailures().get(1).index());
    }

    @Test
    void testNullBatchThrowsException() {
        JenkinsfileException ex = assertThrows(JenkinsfileException.class, () ->
                service.parseBatch(null));
        assertEquals(JenkinsfileException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testNullItemInBatch() {
        List<JenkinsfileApiRequest> items = new ArrayList<>();
        items.add(new JenkinsfileApiRequest("ok", "pipeline { agent any stages { stage('A') { steps { echo 'a' } } } }", true));
        items.add(null);
        items.add(new JenkinsfileApiRequest("ok2", "pipeline { agent any stages { stage('B') { steps { echo 'b' } } } }", true));

        var result = service.parseBatch(items);
        assertEquals(3, result.results().size());
        assertEquals(1, result.partialFailures().size());
        assertEquals(1, result.partialFailures().get(0).index());
        assertEquals("PARSE_FAILURE", result.partialFailures().get(0).errorCode());
    }

    @Test
    void testNullJenkinsfileInBatch() {
        List<JenkinsfileApiRequest> items = new ArrayList<>();
        items.add(new JenkinsfileApiRequest("ok", "pipeline { agent any stages { stage('A') { steps { echo 'a' } } } }", true));
        items.add(new JenkinsfileApiRequest("null-jf", null, true));

        var result = service.parseBatch(items);
        assertEquals(2, result.results().size());
        assertEquals(1, result.partialFailures().size());
        assertEquals(1, result.partialFailures().get(0).index());
    }

    @Test
    void testDiagnosticSeverityLevels() {
        String jenkinsfile = """
                pipeline {
                    agent any
                    stages {
                        stage('Test') {
                            steps {
                                echo 'testing'
                            }
                        }
                    }
                }
                """;
        var result = service.parse("test-sev", jenkinsfile, true);
        for (var diag : result.diagnostics()) {
            String severity = diag.severity();
            assert severity.equals("ERROR") || severity.equals("WARNING") || severity.equals("INFO")
                    : "Invalid severity: " + severity;
        }
    }
}
