package com.devtools.composetopo.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.composetopo.ComposeTopoApiRequest;
import com.devtools.composetopo.ComposeTopoException;
import com.devtools.composetopo.ComposeTopoLimits;
import com.devtools.composetopo.ComposeTopoService;

class ComposeTopoBoundaryTest {

    private final ComposeTopoService service = new ComposeTopoService();

    @Test
    void testBatchSizeExceededThrowsException() {
        List<ComposeTopoApiRequest> items = new ArrayList<>();
        String yaml = "services:\n  a:\n    image: busybox";
        for (int i = 0; i <= ComposeTopoLimits.MAX_BATCH_ITEMS; i++) {
            items.add(ComposeTopoApiRequest.fromStringYaml("item-" + i, yaml, false, true));
        }
        ComposeTopoException ex = assertThrows(ComposeTopoException.class,
                () -> service.analyzeBatch(items));
        assertEquals(ComposeTopoException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testFileSizeExceededThrowsException() {
        StringBuilder sb = new StringBuilder("services:\n");
        while (sb.length() <= ComposeTopoLimits.MAX_COMPOSE_BYTES) {
            sb.append("  dummy-service-").append(sb.length()).append(":\n");
            sb.append("    image: busybox\n");
        }
        ComposeTopoException ex = assertThrows(ComposeTopoException.class,
                () -> service.analyze("large", sb.toString(), false, true));
        assertEquals(ComposeTopoException.ErrorCode.SIZE_REJECTED, ex.getErrorCode());
    }

    @Test
    void testBatchPartialFailureOrderStable() {
        List<ComposeTopoApiRequest> items = new ArrayList<>();
        String goodYaml = "services:\n  a:\n    image: busybox";
        String badYaml = "- this is a list\n- not a map";
        items.add(ComposeTopoApiRequest.fromStringYaml("ok-0", goodYaml, false, true));
        items.add(ComposeTopoApiRequest.fromStringYaml("bad-1", badYaml, false, true));
        items.add(ComposeTopoApiRequest.fromStringYaml("ok-2", goodYaml, false, true));
        items.add(ComposeTopoApiRequest.fromStringYaml("bad-3", badYaml, false, true));
        items.add(ComposeTopoApiRequest.fromStringYaml("ok-4", goodYaml, false, true));

        ComposeTopoService.BatchResult br = service.analyzeBatch(items);
        assertEquals(5, br.results().size());
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertNotNull(br.results().get(2));
        assertNull(br.results().get(3));
        assertNotNull(br.results().get(4));
        assertEquals(2, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
        assertEquals(3, br.partialFailures().get(1).index());
    }

    @Test
    void testEmptyYamlThrowsException() {
        ComposeTopoException ex = assertThrows(ComposeTopoException.class,
                () -> service.analyze("empty", "", false, true));
        assertEquals(ComposeTopoException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }

    @Test
    void testNullYamlThrowsException() {
        ComposeTopoException ex = assertThrows(ComposeTopoException.class,
                () -> service.analyze("null", null, false, true));
        assertEquals(ComposeTopoException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }

    @Test
    void testSingleServiceNoDependencies() {
        String yaml = "services:\n  lonely:\n    image: alpine";
        var r = service.analyze("single", yaml, false, true);
        assertTrue(r.success());
        assertEquals(1, r.serviceCount());
        assertEquals(1, r.layeredStartupOrder().size());
        assertEquals("lonely", r.layeredStartupOrder().get(0).get(0));
    }

    @Test
    void testSelfReferenceCycle() {
        String yaml = """
                services:
                  selfish:
                    depends_on:
                      - selfish
                """;
        ComposeTopoException ex = assertThrows(ComposeTopoException.class,
                () -> service.analyze("self", yaml, false, true));
        assertEquals(ComposeTopoException.ErrorCode.CYCLE_DETECTED, ex.getErrorCode());
    }

    @Test
    void testBatchAllSuccess() {
        List<ComposeTopoApiRequest> items = new ArrayList<>();
        String yaml = "services:\n  a:\n    image: busybox";
        items.add(ComposeTopoApiRequest.fromStringYaml("item-0", yaml, false, true));
        items.add(ComposeTopoApiRequest.fromStringYaml("item-1", yaml, false, true));
        ComposeTopoService.BatchResult br = service.analyzeBatch(items);
        assertEquals(2, br.results().size());
        assertNotNull(br.results().get(0));
        assertNotNull(br.results().get(1));
        assertTrue(br.partialFailures().isEmpty());
    }
}
