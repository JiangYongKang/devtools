package com.devtools.helmvalues.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.helmvalues.HelmValuesApiResponse;
import com.devtools.helmvalues.HelmValuesException;
import com.devtools.helmvalues.HelmValuesLimits;
import com.devtools.helmvalues.HelmValuesService;

class HelmValuesBoundaryTest {

    private final HelmValuesService service = new HelmValuesService();

    @Test
    void testDeepNestingTruncation() {
        StringBuilder baseYaml = new StringBuilder();
        StringBuilder overlayYaml = new StringBuilder();

        for (int i = 0; i < HelmValuesLimits.MAX_NESTING_DEPTH + 5; i++) {
            String indent = "  ".repeat(i);
            baseYaml.append(indent).append("level").append(i).append(":\n");
            overlayYaml.append(indent).append("level").append(i).append(":\n");
        }
        baseYaml.append("  ".repeat(HelmValuesLimits.MAX_NESTING_DEPTH + 5)).append("value: base\n");
        overlayYaml.append("  ".repeat(HelmValuesLimits.MAX_NESTING_DEPTH + 5)).append("value: overlay\n");

        HelmValuesApiResponse response = service.merge(
                "test-deep-nesting",
                baseYaml.toString(),
                overlayYaml.toString(),
                HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                false,
                false
        );

        assertTrue(response.success());
        assertTrue(response.truncatedPaths().size() > 0);
        assertTrue(response.conflictWitnesses().stream()
                .anyMatch(w -> "DEPTH_TRUNCATED".equals(w.type())));
    }

    @Test
    void testSizeRejection() {
        StringBuilder largeYaml = new StringBuilder();
        for (int i = 0; i < HelmValuesLimits.MAX_VALUES_BYTES / 10 + 100; i++) {
            largeYaml.append("key").append(i).append(": value").append(i).append("\n");
        }

        HelmValuesException ex = assertThrows(HelmValuesException.class, () -> {
            service.merge(
                    "test-size",
                    largeYaml.toString(),
                    "key: value",
                    HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                    true,
                    false
            );
        });

        assertEquals(HelmValuesException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testBatchSizeRejection() {
        java.util.List<com.devtools.helmvalues.HelmValuesApiRequest> items = new java.util.ArrayList<>();
        for (int i = 0; i < HelmValuesLimits.MAX_BATCH_PAIRS + 1; i++) {
            items.add(new com.devtools.helmvalues.HelmValuesApiRequest(
                    "merge-" + i,
                    "key: base",
                    "key: overlay",
                    null,
                    null,
                    null
            ));
        }

        HelmValuesException ex = assertThrows(HelmValuesException.class, () -> {
            service.mergeBatch(items);
        });

        assertEquals(HelmValuesException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testBatchPartialSuccess() {
        java.util.List<com.devtools.helmvalues.HelmValuesApiRequest> items = new java.util.ArrayList<>();

        items.add(new com.devtools.helmvalues.HelmValuesApiRequest(
                "ok-1",
                "replicaCount: 1",
                "replicaCount: 2",
                null,
                true,
                null
        ));

        items.add(new com.devtools.helmvalues.HelmValuesApiRequest(
                "fail-1",
                "enabled: true",
                "enabled: \"yes\"",
                null,
                true,
                null
        ));

        items.add(new com.devtools.helmvalues.HelmValuesApiRequest(
                "ok-2",
                "image: {repo: nginx}",
                "image: {tag: latest}",
                null,
                true,
                null
        ));

        HelmValuesService.BatchResult result = service.mergeBatch(items);

        assertEquals(3, result.results().size());
        assertNotNull(result.results().get(0));
        assertNull(result.results().get(1));
        assertNotNull(result.results().get(2));
        assertEquals(1, result.partialFailures().size());
        assertEquals(1, result.partialFailures().get(0).index());
        assertEquals("TYPE_CONFLICT", result.partialFailures().get(0).errorCode());
    }

    @Test
    void testArrayMergeDedup() {
        String baseYaml = """
                items:
                  - name: a
                  - name: b
                """;
        String overlayYaml = """
                items:
                  - name: b
                  - name: c
                """;

        HelmValuesApiResponse response = service.merge(
                "test-dedup",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.MERGE_DEDUP,
                true,
                false
        );

        assertTrue(response.success());
        assertTrue(response.diffHunks().stream()
                .anyMatch(h -> "items".equals(h.keyPath()) && "DEDUP".equals(h.arrayChangeType())));
    }

    @Test
    void testArrayMergePrepend() {
        String baseYaml = """
                items:
                  - base1
                  - base2
                """;
        String overlayYaml = """
                items:
                  - overlay1
                """;

        HelmValuesApiResponse response = service.merge(
                "test-prepend",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.MERGE_PREPEND,
                true,
                false
        );

        assertTrue(response.success());
        assertTrue(response.diffHunks().stream()
                .anyMatch(h -> "items".equals(h.keyPath()) && "PREPEND".equals(h.arrayChangeType())));
    }

    @Test
    void testDiffOnlyMode() {
        String baseYaml = """
                replicaCount: 1
                image:
                  repository: nginx
                """;
        String overlayYaml = """
                replicaCount: 3
                """;

        HelmValuesApiResponse response = service.merge(
                "test-diff-only",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                true,
                true
        );

        assertTrue(response.success());
        assertTrue(response.diffHunks().size() > 0);
        assertNotNull(response.mergedValues());
    }

    @Test
    void testSprigPlaceholderPreservation() {
        String baseYaml = """
                name: "{{ .Release.Name }}"
                namespace: "{{ .Release.Namespace }}"
                """;
        String overlayYaml = """
                replicaCount: "{{ .Values.replicaCount }}"
                """;

        HelmValuesApiResponse response = service.merge(
                "test-sprig",
                baseYaml,
                overlayYaml,
                HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                true,
                false
        );

        assertTrue(response.success());
        assertNotNull(response.mergedValues());
        assertTrue(response.mergedValues().contains("{{ .Release.Name }}"));
    }

    @Test
    void testNullBaseValues() {
        HelmValuesException ex = assertThrows(HelmValuesException.class, () -> {
            service.merge(
                    "test-null-base",
                    null,
                    "key: value",
                    HelmValuesLimits.ArrayMergeStrategy.REPLACE,
                    true,
                    false
            );
        });

        assertNotNull(ex);
    }
}
