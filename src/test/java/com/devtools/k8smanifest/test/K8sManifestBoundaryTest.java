package com.devtools.k8smanifest.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.k8smanifest.K8sManifestApiRequest;
import com.devtools.k8smanifest.K8sManifestException;
import com.devtools.k8smanifest.K8sManifestLimits;
import com.devtools.k8smanifest.K8sManifestService;

class K8sManifestBoundaryTest {

    private final K8sManifestService service = new K8sManifestService();

    @Test
    void testDepthExceededTruncated() {
        StringBuilder manifest = new StringBuilder();
        manifest.append("apiVersion: v1\n");
        manifest.append("kind: ConfigMap\n");
        manifest.append("metadata:\n");
        manifest.append("  name: depth-test\n");
        manifest.append("data:\n");
        for (int i = 0; i < 40; i++) {
            manifest.append("  ".repeat(i + 1)).append("level").append(i).append(":\n");
        }
        manifest.append("  ".repeat(41)).append("value: test\n");

        var result = service.validate("depth-test", manifest.toString(), true, false);
        assertFalse(result.success());
        assertTrue(result.resources().get(0).diagnostics().stream()
                .anyMatch(d -> "DEPTH_EXCEEDED".equals(d.code())));
    }

    @Test
    void testBatchPartialFailure() {
        List<K8sManifestApiRequest> items = new ArrayList<>();

        String goodManifest = """
                apiVersion: v1
                kind: ConfigMap
                metadata:
                  name: good-cm
                """;
        items.add(K8sManifestApiRequest.fromStringManifest("good-1", goodManifest, true, false));

        items.add(K8sManifestApiRequest.fromStringManifest("bad", "invalid yaml content", true, false));

        String goodManifest2 = """
                apiVersion: v1
                kind: Namespace
                metadata:
                  name: test-ns
                """;
        items.add(K8sManifestApiRequest.fromStringManifest("good-2", goodManifest2, true, false));

        var result = service.validateBatch(items);
        assertEquals(3, result.results().size());
        assertTrue(result.results().get(0) != null && result.results().get(0).success());
        assertEquals(null, result.results().get(1));
        assertTrue(result.results().get(2) != null && result.results().get(2).success());
        assertEquals(1, result.partialFailures().size());
        assertEquals(1, result.partialFailures().get(0).index());
        assertEquals("INVALID_MANIFEST", result.partialFailures().get(0).errorCode());
    }

    @Test
    void testBatchSizeExceededThrowsException() {
        List<K8sManifestApiRequest> items = new ArrayList<>();
        String manifest = """
                apiVersion: v1
                kind: ConfigMap
                metadata:
                  name: test
                """;
        for (int i = 0; i < K8sManifestLimits.MAX_BATCH_ITEMS + 1; i++) {
            items.add(K8sManifestApiRequest.fromStringManifest("item-" + i, manifest, true, false));
        }

        K8sManifestException ex = assertThrows(K8sManifestException.class, () ->
                service.validateBatch(items));
        assertEquals(K8sManifestException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testNullManifestThrowsException() {
        K8sManifestException ex = assertThrows(K8sManifestException.class, () ->
                service.validate("test-null", null, true, false));
        assertEquals(K8sManifestException.ErrorCode.INVALID_MANIFEST, ex.getErrorCode());
    }

    @Test
    void testEmptyManifest() {
        var result = service.validate("test-empty", "", true, false);
        assertEquals(0, result.totalResources());
        assertFalse(result.success());
    }

    @Test
    void testBatchWithNullItem() {
        List<K8sManifestApiRequest> items = new ArrayList<>();
        items.add(null);
        String manifest = """
                apiVersion: v1
                kind: ConfigMap
                metadata:
                  name: test
                """;
        items.add(K8sManifestApiRequest.fromStringManifest("good", manifest, true, false));

        var result = service.validateBatch(items);
        assertEquals(2, result.results().size());
        assertEquals(null, result.results().get(0));
        assertTrue(result.results().get(1) != null && result.results().get(1).success());
        assertEquals(1, result.partialFailures().size());
        assertEquals(0, result.partialFailures().get(0).index());
    }

    @Test
    void testSchemaVersionInResponse() {
        String manifest = """
                apiVersion: v1
                kind: ConfigMap
                metadata:
                  name: test
                """;
        var result = service.validate("schema-test", manifest, true, false);
        assertEquals(K8sManifestLimits.SCHEMA_VERSION, result.schemaVersion());
        assertEquals("PLACEHOLDER", result.schemaCompleteness());
        assertEquals("LOW", result.schemaConfidence());
        assertEquals(K8sManifestLimits.VALIDATION_RULES_VERSION, result.validationRulesVersion());
    }

    @Test
    void testDiagnosticSeverityLevels() {
        String manifest = """
                apiVersion: apps/v1
                kind: Deployment
                metadata:
                  name: test-deploy
                spec:
                  selector:
                    matchLabels:
                      app: test
                """;
        var result = service.validate("severity-test", manifest, true, false);
        var diagnostics = result.resources().get(0).diagnostics();
        assertTrue(diagnostics.size() > 0);
        assertTrue(diagnostics.stream().allMatch(d ->
                "ERROR".equals(d.severity()) || "WARNING".equals(d.severity())));
    }

    @Test
    void testNullBatchThrowsException() {
        K8sManifestException ex = assertThrows(K8sManifestException.class, () ->
                service.validateBatch(null));
        assertEquals(K8sManifestException.ErrorCode.INVALID_MANIFEST, ex.getErrorCode());
    }
}
