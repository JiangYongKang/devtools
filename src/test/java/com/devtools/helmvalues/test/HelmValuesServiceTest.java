package com.devtools.helmvalues.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.helmvalues.HelmValuesApiResponse;
import com.devtools.helmvalues.HelmValuesException;
import com.devtools.helmvalues.HelmValuesLimits;
import com.devtools.helmvalues.HelmValuesService;

class HelmValuesServiceTest {

    private final HelmValuesService service = new HelmValuesService();

    @Test
    void testDeepMergeSuccess() {
        String baseYaml = """
                replicaCount: 1
                image:
                  repository: nginx
                  tag: stable
                service:
                  type: ClusterIP
                  port: 80
                """;
        String overlayYaml = """
                replicaCount: 3
                image:
                  tag: latest
                service:
                  port: 8080
                """;

        HelmValuesApiResponse response = service.merge(
                "test-deep",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                true,
                false
        );

        assertTrue(response.success());
        assertNotNull(response.mergedValues());
        assertTrue(response.diffHunks().size() >= 3);
        assertTrue(response.diffHunks().stream()
                .anyMatch(h -> "replicaCount".equals(h.keyPath()) && "3".equals(h.newValue())));
        assertTrue(response.diffHunks().stream()
                .anyMatch(h -> "image.tag".equals(h.keyPath()) && "latest".equals(h.newValue())));
        assertTrue(response.diffHunks().stream()
                .anyMatch(h -> "service.port".equals(h.keyPath()) && "8080".equals(h.newValue())));
    }

    @Test
    void testArrayMergeReplace() {
        String baseYaml = """
                imagePullSecrets:
                  - name: regsecret1
                  - name: regsecret2
                """;
        String overlayYaml = """
                imagePullSecrets:
                  - name: newsecret
                """;

        HelmValuesApiResponse response = service.merge(
                "test-array-replace",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                true,
                false
        );

        assertTrue(response.success());
        assertEquals(1, response.mergeStats().arrayMergeCount());
        assertTrue(response.diffHunks().stream()
                .anyMatch(h -> "imagePullSecrets".equals(h.keyPath()) && "REPLACE".equals(h.arrayChangeType())));
    }

    @Test
    void testArrayMergeAppend() {
        String baseYaml = """
                imagePullSecrets:
                  - name: regsecret1
                """;
        String overlayYaml = """
                imagePullSecrets:
                  - name: regsecret2
                """;

        HelmValuesApiResponse response = service.merge(
                "test-array-append",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.MERGE_APPEND,
                true,
                false
        );

        assertTrue(response.success());
        assertTrue(response.diffHunks().stream()
                .anyMatch(h -> "imagePullSecrets".equals(h.keyPath()) && "APPEND".equals(h.arrayChangeType())));
    }

    @Test
    void testTypeConflictBlocked() {
        String baseYaml = """
                enabled: true
                """;
        String overlayYaml = """
                enabled: "yes"
                """;

        HelmValuesException ex = assertThrows(HelmValuesException.class, () -> {
            service.merge(
                    "test-type-conflict",
                    baseYaml,
                    overlayYaml,
                    HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                    true,
                    false
            );
        });

        assertEquals(HelmValuesException.ErrorCode.TYPE_CONFLICT, ex.getErrorCode());
        assertEquals("enabled", ex.getKeyPath());
    }

    @Test
    void testTypeConflictWitness() {
        String baseYaml = """
                enabled: true
                """;
        String overlayYaml = """
                enabled: "yes"
                """;

        HelmValuesApiResponse response = service.merge(
                "test-type-witness",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                false,
                false
        );

        assertTrue(response.success());
        assertEquals(1, response.conflictWitnesses().size());
        assertEquals("TYPE_CONFLICT", response.conflictWitnesses().get(0).type());
        assertEquals("enabled", response.conflictWitnesses().get(0).keyPath());
    }

    @Test
    void testEmptyOverlay() {
        String baseYaml = "replicaCount: 1";
        String overlayYaml = "";

        HelmValuesApiResponse response = service.merge(
                "test-empty-overlay",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                true,
                false
        );

        assertTrue(response.success());
        assertEquals(HelmValuesLimits.EMPTY_OVERLAY_CODE, response.emptyOverlayCode());
    }

    @Test
    void testNullOverlay() {
        String baseYaml = """
                replicaCount: 1
                image:
                  repository: nginx
                """;
        String overlayYaml = """
                image: null
                """;

        HelmValuesApiResponse response = service.merge(
                "test-null-overlay",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                true,
                false
        );

        assertTrue(response.success());
        assertTrue(response.diffHunks().stream()
                .anyMatch(h -> "image".equals(h.keyPath()) && "MODIFY".equals(h.operation())));
    }

    @Test
    void testNestedArrayMerge() {
        String baseYaml = """
                containers:
                  - name: app
                    ports:
                      - containerPort: 80
                  - name: sidecar
                """;
        String overlayYaml = """
                containers:
                  - name: app
                    ports:
                      - containerPort: 80
                      - containerPort: 443
                """;

        HelmValuesApiResponse response = service.merge(
                "test-nested-array",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                true,
                false
        );

        assertTrue(response.success());
        assertTrue(response.mergeStats().arrayMergeCount() > 0);
    }

    @Test
    void testBoolStringConflict() {
        String baseYaml = """
                debug: false
                """;
        String overlayYaml = """
                debug: "false"
                """;

        HelmValuesException ex = assertThrows(HelmValuesException.class, () -> {
            service.merge(
                    "test-bool-string",
                    baseYaml,
                    overlayYaml,
                    HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                    true,
                    false
            );
        });

        assertEquals(HelmValuesException.ErrorCode.TYPE_CONFLICT, ex.getErrorCode());
        assertEquals("debug", ex.getKeyPath());
    }
}
