package com.devtools.ghactions.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.devtools.ghactions.GhActionsApiResponse;
import com.devtools.ghactions.GhActionsException;
import com.devtools.ghactions.GhActionsLimits;
import com.devtools.ghactions.GhActionsParser;
import com.devtools.ghactions.GhActionsService;

class GhActionsServiceCoreTest {

    private final GhActionsService service = new GhActionsService();

    @Test
    void testNeedsChainAnalysis() {
        String yaml = """
                name: test
                jobs:
                  build:
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo build
                  test:
                    needs: build
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo test
                  deploy:
                    needs: test
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo deploy
                """;

        GhActionsApiResponse resp = service.summarize("wf-001", yaml, true, false);

        assertTrue(resp.success());
        assertEquals(3, resp.totalJobs());
        assertFalse(resp.hasCycle());

        assertTrue(resp.jobAdjacency().containsKey("build"));
        assertTrue(resp.jobAdjacency().containsKey("test"));
        assertTrue(resp.jobAdjacency().containsKey("deploy"));

        assertTrue(resp.jobAdjacency().get("build").isEmpty());
        assertEquals(1, resp.jobAdjacency().get("test").size());
        assertEquals("build", resp.jobAdjacency().get("test").getFirst());
        assertEquals(1, resp.jobAdjacency().get("deploy").size());
        assertEquals("test", resp.jobAdjacency().get("deploy").getFirst());

        assertEquals(3, resp.topologicalLevels().size());
        assertEquals("build", resp.topologicalLevels().getFirst().getFirst());
        assertEquals("test", resp.topologicalLevels().get(1).getFirst());
        assertEquals("deploy", resp.topologicalLevels().get(2).getFirst());
    }

    @Test
    void testMatrixPlaceholder() {
        String yaml = """
                name: test
                jobs:
                  build:
                    runs-on: ubuntu-latest
                    strategy:
                      matrix:
                        os: [ubuntu-latest, windows-latest, macos-latest]
                        jdk: [8, 11, 17]
                    steps:
                      - run: echo build
                """;

        GhActionsApiResponse resp = service.summarize("wf-matrix", yaml, true, false);

        assertTrue(resp.success());
        assertTrue(resp.hasMatrix());
        assertNotNull(resp.jobDetails().get("build"));
        assertTrue(resp.jobDetails().get("build").hasMatrix());
        assertEquals(3, resp.jobDetails().get("build").matrixDimensions().get("os"));
        assertEquals(3, resp.jobDetails().get("build").matrixDimensions().get("jdk"));
        assertEquals(9, resp.jobDetails().get("build").matrixExpansionCount());
        assertFalse(resp.jobDetails().get("build").isMatrixPlaceholder());
    }

    @Test
    void testMatrixLargePlaceholder() {
        StringBuilder sb = new StringBuilder();
        sb.append("name: test\n");
        sb.append("jobs:\n");
        sb.append("  build:\n");
        sb.append("    runs-on: ubuntu-latest\n");
        sb.append("    strategy:\n");
        sb.append("      matrix:\n");
        sb.append("        dim1: [");
        for (int i = 0; i < 10; i++) {
            if (i > 0) sb.append(", ");
            sb.append("v").append(i);
        }
        sb.append("]\n");
        sb.append("        dim2: [");
        for (int i = 0; i < 10; i++) {
            if (i > 0) sb.append(", ");
            sb.append("v").append(i);
        }
        sb.append("]\n");
        sb.append("    steps:\n");
        sb.append("      - run: echo build\n");

        GhActionsApiResponse resp = service.summarize("wf-large-matrix", sb.toString(), true, false);

        assertTrue(resp.success());
        assertTrue(resp.hasMatrix());
        assertTrue(resp.jobDetails().get("build").isMatrixPlaceholder());
        assertTrue(resp.jobDetails().get("build").matrixExpansionCount() > GhActionsLimits.MAX_MATRIX_EXPANSION);
    }

    @Test
    void testCycleDetection() {
        String yaml = """
                name: test
                jobs:
                  jobA:
                    needs: jobB
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo A
                  jobB:
                    needs: jobA
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo B
                """;

        GhActionsApiResponse resp = service.summarize("wf-cycle", yaml, true, false);

        assertTrue(resp.success());
        assertTrue(resp.hasCycle());
        assertFalse(resp.cycleWitnesses().isEmpty());
        assertEquals("DFS_THREE_COLOR", resp.cycleWitnesses().getFirst().detectionMethod());
        assertFalse(resp.cycleWitnesses().getFirst().cyclePath().isEmpty());
    }

    @Test
    void testCycleDetectionFailOnCycle() {
        String yaml = """
                name: test
                jobs:
                  jobA:
                    needs: jobB
                    runs-on: ubuntu-latest
                  jobB:
                    needs: jobA
                    runs-on: ubuntu-latest
                """;

        GhActionsException ex = assertThrows(GhActionsException.class, () ->
                service.summarize("wf-cycle-fail", yaml, true, true));
        assertEquals(GhActionsException.ErrorCode.NEEDS_CYCLE, ex.getErrorCode());
    }

    @Test
    void testUnknownJobRef() {
        String yaml = """
                name: test
                jobs:
                  jobA:
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo A
                  jobB:
                    needs: [jobA, nonexistent_job]
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo B
                """;

        GhActionsApiResponse resp = service.summarize("wf-unknown", yaml, true, false);

        assertTrue(resp.success());
        assertTrue(resp.hasUnknownJobRef());
        assertFalse(resp.unknownJobRefs().isEmpty());
        assertEquals("jobB", resp.unknownJobRefs().getFirst().sourceJob());
        assertEquals("nonexistent_job", resp.unknownJobRefs().getFirst().refJobId());
    }

    @Test
    void testSecretsMasking() {
        String yaml = """
                name: test
                jobs:
                  build:
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo ${{ secrets.MY_SECRET }}
                      - run: echo ${{ secrets.API_KEY }}
                """;

        GhActionsApiResponse resp = service.summarize("wf-secrets", yaml, true, false);

        assertTrue(resp.success());
        assertTrue(resp.secretsMasked());
        assertEquals(1, resp.totalJobs());
    }

    @Test
    void testReusableWorkflowCall() {
        String yaml = """
                name: test
                jobs:
                  call-workflow:
                    uses: octo-org/this-repo/.github/workflows/workflow-1.yml@main
                    secrets: inherit
                  local-call:
                    uses: ./.github/workflows/build.yml
                """;

        GhActionsApiResponse resp = service.summarize("wf-reusable", yaml, true, false);

        assertTrue(resp.success());
        assertTrue(resp.hasReusableWorkflow());
        assertFalse(resp.reusableCalls().isEmpty());
        assertTrue(resp.jobDetails().get("call-workflow").isReusableCall());
        assertTrue(resp.jobDetails().get("local-call").isReusableCall());
        assertEquals("REUSABLE_CALL", resp.jobDetails().get("call-workflow").jobType());
    }

    @Test
    void testMultiNeedDependencies() {
        String yaml = """
                name: test
                jobs:
                  build-linux:
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo build-linux
                  build-win:
                    runs-on: windows-latest
                    steps:
                      - run: echo build-win
                  test:
                    needs: [build-linux, build-win]
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo test
                  deploy:
                    needs: test
                    runs-on: ubuntu-latest
                    steps:
                      - run: echo deploy
                """;

        GhActionsApiResponse resp = service.summarize("wf-multi", yaml, true, false);

        assertTrue(resp.success());
        assertEquals(4, resp.totalJobs());
        assertEquals(2, resp.jobAdjacency().get("test").size());
        assertTrue(resp.jobAdjacency().get("test").contains("build-linux"));
        assertTrue(resp.jobAdjacency().get("test").contains("build-win"));

        assertEquals(3, resp.topologicalLevels().size());
        assertEquals(2, resp.topologicalLevels().getFirst().size());
        assertEquals(1, resp.topologicalLevels().get(1).size());
        assertEquals("test", resp.topologicalLevels().get(1).getFirst());
        assertEquals(1, resp.topologicalLevels().get(2).size());
        assertEquals("deploy", resp.topologicalLevels().get(2).getFirst());
    }

    @Test
    void testParseOptionsDefaults() {
        GhActionsParser.ParseOptions opts = GhActionsParser.ParseOptions.defaults();
        assertTrue(opts.maskSecrets());
        assertFalse(opts.failOnCycle());
    }

    @Test
    void testSummarizeParsed() {
        String yaml = """
                name: test
                jobs:
                  build:
                    runs-on: ubuntu-latest
                  test:
                    needs: build
                    runs-on: ubuntu-latest
                """;
        GhActionsParser.ParseOptions opts = GhActionsParser.ParseOptions.defaults();
        GhActionsParser.ParseResult parsed = GhActionsParser.parse("wf-parsed", yaml, opts);
        GhActionsApiResponse resp = service.summarizeParsed(parsed);

        assertTrue(resp.success());
        assertEquals(2, resp.totalJobs());
        assertEquals("wf-parsed", resp.workflowId());
        assertTrue(resp.jobAdjacency().containsKey("build"));
        assertTrue(resp.jobAdjacency().containsKey("test"));
    }
}
