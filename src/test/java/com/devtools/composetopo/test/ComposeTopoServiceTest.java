package com.devtools.composetopo.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.composetopo.ComposeTopoApiResponse;
import com.devtools.composetopo.ComposeTopoException;
import com.devtools.composetopo.ComposeTopoService;

class ComposeTopoServiceTest {

    private final ComposeTopoService service = new ComposeTopoService();

    @Test
    void testChainDependencyOrder() {
        String yaml = """
                services:
                  db:
                    image: postgres
                  cache:
                    image: redis
                    depends_on:
                      - db
                  app:
                    image: myapp
                    depends_on:
                      - cache
                """;
        ComposeTopoApiResponse r = service.analyze("test", yaml, false, true);
        assertTrue(r.success());
        assertFalse(r.hasCycle());
        assertEquals(3, r.serviceCount());
        List<List<String>> layers = r.layeredStartupOrder();
        assertEquals(3, layers.size());
        assertEquals("db", layers.get(0).get(0));
        assertEquals("cache", layers.get(1).get(0));
        assertEquals("app", layers.get(2).get(0));
    }

    @Test
    void testCycleDetectionThrowsException() {
        String yaml = """
                services:
                  a:
                    depends_on: ["b"]
                  b:
                    depends_on: ["c"]
                  c:
                    depends_on: ["a"]
                """;
        ComposeTopoException ex = assertThrows(ComposeTopoException.class,
                () -> service.analyze("cycle", yaml, false, true));
        assertEquals(ComposeTopoException.ErrorCode.CYCLE_DETECTED, ex.getErrorCode());
        assertTrue(ex.getDetail().contains("a"));
        assertTrue(ex.getDetail().contains("b"));
        assertTrue(ex.getDetail().contains("c"));
    }

    @Test
    void testCycleDetectionFailOnCycleFalse() {
        String yaml = """
                services:
                  a:
                    depends_on: ["b"]
                  b:
                    depends_on: ["a"]
                """;
        ComposeTopoApiResponse r = service.analyze("cycle", yaml, false, false);
        assertTrue(r.hasCycle());
        assertFalse(r.cycleWitness().isEmpty());
        assertTrue(r.layeredStartupOrder().isEmpty());
    }

    @Test
    void testEmptyServicesReturnsExplicitEmpty() {
        String yaml = "version: '3.8'";
        ComposeTopoApiResponse r = service.analyze("empty", yaml, false, true);
        assertTrue(r.isEmptyServices());
        assertEquals(0, r.serviceCount());
        assertTrue(r.adjacencyList().isEmpty());
        assertTrue(r.success());
    }

    @Test
    void testUnknownServiceRefRecorded() {
        String yaml = """
                services:
                  app:
                    depends_on:
                      - db
                      - cache
                """;
        ComposeTopoApiResponse r = service.analyze("unknown", yaml, false, true);
        assertTrue(r.success());
        assertEquals(2, r.unknownServiceRefs().size());
        assertEquals("app", r.unknownServiceRefs().get(0).fromService());
        assertEquals("db", r.unknownServiceRefs().get(0).refService());
    }

    @Test
    void testParallelServicesInSameLayer() {
        String yaml = """
                services:
                  db:
                    image: postgres
                  cache:
                    image: redis
                  app:
                    image: myapp
                    depends_on:
                      - db
                      - cache
                """;
        ComposeTopoApiResponse r = service.analyze("parallel", yaml, false, true);
        assertTrue(r.success());
        List<List<String>> layers = r.layeredStartupOrder();
        assertEquals(2, layers.size());
        assertEquals(2, layers.get(0).size());
        assertTrue(layers.get(0).contains("db"));
        assertTrue(layers.get(0).contains("cache"));
        assertEquals("app", layers.get(1).get(0));
    }

    @Test
    void testInvalidYamlThrowsException() {
        String yaml = "this is not valid yaml: :::";
        ComposeTopoException ex = assertThrows(ComposeTopoException.class,
                () -> service.analyze("bad", yaml, false, true));
        assertEquals(ComposeTopoException.ErrorCode.INVALID_YAML, ex.getErrorCode());
    }
}
