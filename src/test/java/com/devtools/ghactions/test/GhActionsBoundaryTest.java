package com.devtools.ghactions.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.ghactions.GhActionsApiRequest;
import com.devtools.ghactions.GhActionsApiResponse;
import com.devtools.ghactions.GhActionsException;
import com.devtools.ghactions.GhActionsLimits;
import com.devtools.ghactions.GhActionsService;

class GhActionsBoundaryTest {

    private final GhActionsService service = new GhActionsService();

    @Test
    void testInvalidYaml() {
        String invalidYaml = "not: valid: yaml: :::";

        GhActionsException ex = assertThrows(GhActionsException.class, () ->
                service.summarize("wf-invalid", invalidYaml, true, false));
        assertEquals(GhActionsException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }

    @Test
    void testEmptyWorkflow() {
        GhActionsException ex = assertThrows(GhActionsException.class, () ->
                service.summarize("wf-empty", "", true, false));
        assertEquals(GhActionsException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }

    @Test
    void testNullWorkflow() {
        GhActionsException ex = assertThrows(GhActionsException.class, () ->
                service.summarize("wf-null", null, true, false));
        assertEquals(GhActionsException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }

    @Test
    void testNoJobsSection() {
        String yaml = """
                name: test
                on: push
                """;

        GhActionsException ex = assertThrows(GhActionsException.class, () ->
                service.summarize("wf-nojobs", yaml, true, false));
        assertEquals(GhActionsException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }

    @Test
    void testSizeRejectedWorkflow() {
        StringBuilder sb = new StringBuilder();
        sb.append("name: test\n");
        sb.append("jobs:\n");
        sb.append("  job1:\n");
        sb.append("    runs-on: ubuntu-latest\n");
        sb.append("    steps:\n");
        sb.append("      - run: |\n");
        while (sb.length() < GhActionsLimits.MAX_WORKFLOW_BYTES + 1000) {
            sb.append("          echo aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\n");
        }

        GhActionsException ex = assertThrows(GhActionsException.class, () ->
                service.summarize("wf-large", sb.toString(), true, false));
        assertEquals(GhActionsException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testJobsExceeded() {
        StringBuilder sb = new StringBuilder();
        sb.append("name: test\n");
        sb.append("jobs:\n");
        for (int i = 0; i < GhActionsLimits.MAX_JOBS + 10; i++) {
            sb.append("  job").append(i).append(":\n");
            sb.append("    runs-on: ubuntu-latest\n");
            sb.append("    steps:\n");
            sb.append("      - run: echo job").append(i).append("\n");
        }

        GhActionsException ex = assertThrows(GhActionsException.class, () ->
                service.summarize("wf-toomany", sb.toString(), true, false));
        assertEquals(GhActionsException.ErrorCode.JOBS_EXCEEDED, ex.getErrorCode());
    }

    @Test
    void testBatchWithPartialFailure() {
        String goodYaml1 = """
                name: test1
                jobs:
                  build:
                    runs-on: ubuntu-latest
                """;
        String badYaml = "invalid: yaml: :::";
        String goodYaml2 = """
                name: test2
                jobs:
                  test:
                    runs-on: ubuntu-latest
                """;

        List<GhActionsApiRequest> items = new ArrayList<>();
        items.add(GhActionsApiRequest.fromStringYaml("ok-1", goodYaml1, true, false));
        items.add(GhActionsApiRequest.fromStringYaml("bad", badYaml, true, false));
        items.add(GhActionsApiRequest.fromStringYaml("ok-2", goodYaml2, true, false));

        GhActionsService.BatchResult result = service.summarizeBatch(items);

        assertEquals(3, result.results().size());
        assertNotNull(result.results().getFirst());
        assertTrue(result.results().getFirst().success());
        assertNull(result.results().get(1));
        assertNotNull(result.results().get(2));
        assertTrue(result.results().get(2).success());

        assertEquals(1, result.partialFailures().size());
        assertEquals(1, result.partialFailures().getFirst().index());
        assertEquals("INVALID_YAML", result.partialFailures().getFirst().errorCode());
    }

    @Test
    void testBatchExceeded() {
        List<GhActionsApiRequest> items = new ArrayList<>();
        String dummyYaml = "name: t\njobs:\n  j:\n    runs-on: u\n";
        for (int i = 0; i < GhActionsLimits.MAX_BATCH_ITEMS + 5; i++) {
            items.add(GhActionsApiRequest.fromStringYaml("wf-" + i, dummyYaml, true, false));
        }

        GhActionsException ex = assertThrows(GhActionsException.class, () ->
                service.summarizeBatch(items));
        assertEquals(GhActionsException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testBatchWithNullItem() {
        List<GhActionsApiRequest> items = new ArrayList<>();
        String goodYaml = "name: t\njobs:\n  j:\n    runs-on: u\n";
        items.add(GhActionsApiRequest.fromStringYaml("ok", goodYaml, true, false));
        items.add(null);
        items.add(GhActionsApiRequest.fromStringYaml("ok2", goodYaml, true, false));

        GhActionsService.BatchResult result = service.summarizeBatch(items);

        assertEquals(3, result.results().size());
        assertNotNull(result.results().getFirst());
        assertNull(result.results().get(1));
        assertNotNull(result.results().get(2));

        assertEquals(1, result.partialFailures().size());
        assertEquals(1, result.partialFailures().getFirst().index());
        assertEquals("INVALID_YAML", result.partialFailures().getFirst().errorCode());
    }

    @Test
    void testBatchNull() {
        GhActionsException ex = assertThrows(GhActionsException.class, () ->
                service.summarizeBatch(null));
        assertEquals(GhActionsException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }

    @Test
    void testSingleJobNoNeeds() {
        String yaml = """
                name: test
                jobs:
                  standalone:
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo alone
                """;

        GhActionsApiResponse resp = service.summarize("wf-single", yaml, true, false);

        assertTrue(resp.success());
        assertEquals(1, resp.totalJobs());
        assertTrue(resp.jobAdjacency().get("standalone").isEmpty());
        assertEquals(1, resp.topologicalLevels().size());
        assertEquals("standalone", resp.topologicalLevels().getFirst().getFirst());
        assertFalse(resp.hasCycle());
        assertFalse(resp.hasUnknownJobRef());
    }

    @Test
    void testMultipleNeedsIncludingUnknown() {
        String yaml = """
                name: test
                jobs:
                  a:
                    runs-on: ubuntu-latest
                  b:
                    needs: a
                    runs-on: ubuntu-latest
                  c:
                    needs: [a, b, unknown1, unknown2]
                    runs-on: ubuntu-latest
                """;

        GhActionsApiResponse resp = service.summarize("wf-mix", yaml, true, false);

        assertTrue(resp.success());
        assertTrue(resp.hasUnknownJobRef());
        assertEquals(2, resp.unknownJobRefs().size());
        assertEquals("c", resp.unknownJobRefs().getFirst().sourceJob());
        assertEquals("c", resp.unknownJobRefs().get(1).sourceJob());
    }
}
