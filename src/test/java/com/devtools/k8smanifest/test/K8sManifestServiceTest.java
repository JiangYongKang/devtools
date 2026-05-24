package com.devtools.k8smanifest.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.devtools.k8smanifest.K8sManifestException;
import com.devtools.k8smanifest.K8sManifestService;

class K8sManifestServiceTest {

    private final K8sManifestService service = new K8sManifestService();

    @Test
    void testValidateDeploymentSuccess() {
        String manifest = """
                apiVersion: apps/v1
                kind: Deployment
                metadata:
                  name: test-deploy
                spec:
                  replicas: 3
                  selector:
                    matchLabels:
                      app: test
                  template:
                    metadata:
                      labels:
                        app: test
                    spec:
                      containers:
                      - name: test
                        image: nginx
                """;
        var result = service.validate("test-deploy", manifest, true, false);
        assertEquals("test-deploy", result.manifestId());
        assertTrue(result.success());
        assertEquals(1, result.totalResources());
        assertEquals(0, result.totalDiagnostics());
        assertEquals("Deployment", result.resources().get(0).kind());
        assertEquals("apps/v1", result.resources().get(0).apiVersion());
    }

    @Test
    void testValidateDeploymentMissingRequired() {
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
        var result = service.validate("test-missing", manifest, true, false);
        assertFalse(result.success());
        assertTrue(result.totalDiagnostics() > 0);
        var missingDiagnostics = result.resources().get(0).diagnostics().stream()
                .filter(d -> "MISSING_REQUIRED".equals(d.code()))
                .toList();
        assertTrue(missingDiagnostics.size() >= 2);
        assertTrue(missingDiagnostics.stream().anyMatch(d -> "/spec/replicas".equals(d.missingField())));
        assertTrue(missingDiagnostics.stream().anyMatch(d -> "/spec/template".equals(d.missingField())));
    }

    @Test
    void testValidateUnknownKindThrowsException() {
        String manifest = """
                apiVersion: custom.example.com/v1
                kind: MyCustomResource
                metadata:
                  name: test-crd
                spec:
                  foo: bar
                """;
        K8sManifestException ex = assertThrows(K8sManifestException.class, () ->
                service.validate("test-unknown", manifest, true, false));
        assertEquals(K8sManifestException.ErrorCode.KIND_UNKNOWN, ex.getErrorCode());
    }

    @Test
    void testValidateUnknownKindRecordDiagnostic() {
        String manifest = """
                apiVersion: custom.example.com/v1
                kind: MyCustomResource
                metadata:
                  name: test-crd
                spec:
                  foo: bar
                """;
        var result = service.validate("test-unknown-warn", manifest, false, false);
        assertFalse(result.success());
        assertEquals(1, result.totalDiagnostics());
        assertEquals("KIND_UNKNOWN", result.resources().get(0).diagnostics().get(0).code());
        assertEquals("ERROR", result.resources().get(0).diagnostics().get(0).severity());
    }

    @Test
    void testValidateMultiDocumentYaml() {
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
                data:
                  key: value
                ---
                apiVersion: v1
                kind: Secret
                metadata:
                  name: test-secret
                  namespace: test-ns
                type: Opaque
                data:
                  key: dmFsdWU=
                """;
        var result = service.validate("test-multi", manifest, true, false);
        assertTrue(result.success());
        assertEquals(3, result.totalResources());
        assertEquals("Namespace", result.resources().get(0).kind());
        assertEquals("ConfigMap", result.resources().get(1).kind());
        assertEquals("Secret", result.resources().get(2).kind());
    }

    @Test
    void testValidateJsonPointerPathLocation() {
        String manifest = """
                apiVersion: apps/v1
                kind: Deployment
                metadata:
                  name: test-deploy
                spec:
                  selector:
                    matchLabels:
                      app: test
                  template:
                    metadata:
                      labels:
                        app: test
                    spec:
                      containers:
                      - name: test
                        image: nginx
                """;
        var result = service.validate("test-path", manifest, true, false);
        assertFalse(result.success());
        var diagnostics = result.resources().get(0).diagnostics();
        assertTrue(diagnostics.stream().anyMatch(d -> "/spec/replicas".equals(d.path())));
        assertTrue(diagnostics.stream().allMatch(d -> d.severity() != null));
        assertTrue(diagnostics.stream().allMatch(d -> d.path() != null && d.path().startsWith("/")));
    }

    @Test
    void testInvalidManifestThrowsException() {
        String manifest = "this is not valid yaml or json";
        K8sManifestException ex = assertThrows(K8sManifestException.class, () ->
                service.validate("test-invalid", manifest, true, false));
        assertEquals(K8sManifestException.ErrorCode.INVALID_MANIFEST, ex.getErrorCode());
    }

    @Test
    void testDeterministicValidation() {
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
        var r1 = service.validate("det", manifest, true, false);
        var r2 = service.validate("det", manifest, true, false);
        assertEquals(r1.totalResources(), r2.totalResources());
        assertEquals(r1.totalDiagnostics(), r2.totalDiagnostics());
        assertEquals(r1.resources().get(0).diagnostics().size(),
                r2.resources().get(0).diagnostics().size());
    }

    @Test
    void testValidateServiceSuccess() {
        String manifest = """
                apiVersion: v1
                kind: Service
                metadata:
                  name: test-svc
                spec:
                  selector:
                    app: test
                  ports:
                  - port: 80
                    targetPort: 8080
                """;
        var result = service.validate("test-svc", manifest, true, false);
        assertTrue(result.success());
        assertEquals(1, result.totalResources());
        assertEquals("Service", result.resources().get(0).kind());
    }

    @Test
    void testValidateMissingApiVersionAndKind() {
        String manifest = """
                metadata:
                  name: test
                spec:
                  foo: bar
                """;
        var result = service.validate("test-missing-both", manifest, false, false);
        assertFalse(result.success());
        var diagnostics = result.resources().get(0).diagnostics();
        assertTrue(diagnostics.stream().anyMatch(d -> "/apiVersion".equals(d.path())));
        assertTrue(diagnostics.stream().anyMatch(d -> "/kind".equals(d.path())));
    }
}
