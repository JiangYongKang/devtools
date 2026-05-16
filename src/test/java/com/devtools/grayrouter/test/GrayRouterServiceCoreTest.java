package com.devtools.grayrouter.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.grayrouter.*;

import java.util.*;

class GrayRouterServiceCoreTest {

    private GrayRouterService service;
    private static final String NAMESPACE = "test";
    private static final String VERSION = "v1";
    private static final String SALT = "test_salt_2024";

    @BeforeEach
    void setUp() {
        service = new GrayRouterService();
    }

    @Test
    void testPercentageBucketRouting() {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("blue", 5000);
        percentages.put("green", 5000);

        Map<String, GrayRouterConfig> routes = new HashMap<>();
        routes.put("checkout_flow", new GrayRouterConfig(
                "checkout_flow", NAMESPACE, VERSION, SALT,
                percentages, null, null, "blue"
        ));
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        List<RouteRequest> requests = List.of(
                new RouteRequest("checkout_flow", "user_001", NAMESPACE, VERSION),
                new RouteRequest("checkout_flow", "user_002", NAMESPACE, VERSION)
        );
        BatchRouteResult result = service.batchRoute(requests);

        assertTrue(result.allSuccess());
        assertEquals(2, result.successCount());
        assertEquals(0, result.errorCount());

        for (RouteResult item : result.results()) {
            assertNotNull(item.target());
            assertTrue(item.target().equals("blue") || item.target().equals("green"));
            assertEquals("PERCENTAGE_BUCKET", item.reasonCode());
            assertTrue(item.bucket() >= 0 && item.bucket() < 10000);
        }
    }

    @Test
    void testWhitelistMatchPriority() {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("blue", 10000);
        percentages.put("green", 0);

        List<String> whitelist = List.of("vip_user_001", "vip_user_002");

        Map<String, GrayRouterConfig> routes = new HashMap<>();
        routes.put("new_feature", new GrayRouterConfig(
                "new_feature", NAMESPACE, VERSION, SALT,
                percentages, whitelist, null, "green"
        ));
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        List<RouteRequest> requests = List.of(
                new RouteRequest("new_feature", "vip_user_001", NAMESPACE, VERSION),
                new RouteRequest("new_feature", "regular_user", NAMESPACE, VERSION)
        );
        BatchRouteResult result = service.batchRoute(requests);

        assertTrue(result.allSuccess());

        RouteResult vipResult = result.results().get(0);
        assertEquals("green", vipResult.target());
        assertEquals("WHITELIST_MATCH", vipResult.reasonCode());

        RouteResult regularResult = result.results().get(1);
        assertEquals("blue", regularResult.target());
        assertEquals("PERCENTAGE_BUCKET", regularResult.reasonCode());
    }

    @Test
    void testDeterministicRoutingWithSalt() {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("A", 3000);
        percentages.put("B", 7000);

        Map<String, GrayRouterConfig> routes = new HashMap<>();
        routes.put("ab_test", new GrayRouterConfig(
                "ab_test", NAMESPACE, VERSION, SALT,
                percentages, null, null, "A"
        ));
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        RouteRequest request = new RouteRequest("ab_test", "user_deterministic", NAMESPACE, VERSION);

        BatchRouteResult result1 = service.batchRoute(List.of(request));
        BatchRouteResult result2 = service.batchRoute(List.of(request));

        assertEquals(result1.results().get(0).target(), result2.results().get(0).target());
        assertEquals(result1.results().get(0).bucket(), result2.results().get(0).bucket());
    }

    @Test
    void testInvalidPercentageThrows() {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("A", 5000);
        percentages.put("B", 5001);

        Map<String, GrayRouterConfig> routes = new HashMap<>();

        assertThrows(GrayRouterException.class, () -> {
            routes.put("bad_config", new GrayRouterConfig(
                    "bad_config", NAMESPACE, VERSION, SALT,
                    percentages, null, null, "A"
            ));
        });
    }

    @Test
    void testNegativePercentageThrows() {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("A", -100);
        percentages.put("B", 10100);

        assertThrows(GrayRouterException.class, () -> {
            new GrayRouterConfig(
                    "bad_config", NAMESPACE, VERSION, SALT,
                    percentages, null, null, "A"
            );
        });
    }

    @Test
    void testUnknownRouteReturnsError() {
        Map<String, GrayRouterConfig> routes = new HashMap<>();
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        List<RouteRequest> requests = List.of(
                new RouteRequest("unknown_route", "user1", NAMESPACE, VERSION)
        );
        BatchRouteResult result = service.batchRoute(requests);

        assertFalse(result.allSuccess());
        assertEquals(1, result.errorCount());
        assertEquals("UNKNOWN_ROUTE", result.results().get(0).errorCode());
    }

    @Test
    void testEmptyStickyKeyReturnsEmptyResult() {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("blue", 10000);

        Map<String, GrayRouterConfig> routes = new HashMap<>();
        routes.put("test_route", new GrayRouterConfig(
                "test_route", NAMESPACE, VERSION, SALT,
                percentages, null, null, "blue"
        ));
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        List<RouteRequest> requests = List.of(
                new RouteRequest("test_route", "", NAMESPACE, VERSION),
                new RouteRequest("test_route", null, NAMESPACE, VERSION)
        );
        BatchRouteResult result = service.batchRoute(requests);

        assertTrue(result.allSuccess());
        assertEquals("EMPTY_CONTEXT", result.results().get(0).reasonCode());
        assertEquals("EMPTY_CONTEXT", result.results().get(1).reasonCode());
    }

    @Test
    void testWhitelistTruncationMarker() {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("A", 10000);

        List<String> longWhitelist = new ArrayList<>();
        for (int i = 0; i < GrayRouterService.getMaxWhitelistSize() + 100; i++) {
            longWhitelist.add("user_" + i);
        }

        Map<String, GrayRouterConfig> routes = new HashMap<>();
        routes.put("large_whitelist_route", new GrayRouterConfig(
                "large_whitelist_route", NAMESPACE, VERSION, SALT,
                percentages, longWhitelist, null, "A"
        ));
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        List<RouteRequest> requests = List.of(
                new RouteRequest("large_whitelist_route", "user_0", NAMESPACE, VERSION)
        );
        BatchRouteResult result = service.batchRoute(requests);

        assertTrue(result.allSuccess());
        assertTrue(result.results().get(0).whitelistTruncated());
    }

    @Test
    void testStickyKeyTooLongReturnsError() {
        Map<String, GrayRouterConfig> routes = new HashMap<>();
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        String longKey = "a".repeat(GrayRouterService.getMaxStickyKeyLength() + 1);
        List<RouteRequest> requests = List.of(
                new RouteRequest("route", longKey, NAMESPACE, VERSION)
        );
        BatchRouteResult result = service.batchRoute(requests);

        assertFalse(result.allSuccess());
        assertEquals("KEY_TOO_LONG", result.results().get(0).errorCode());
    }

    @Test
    void testBatchSizeExceededThrows() {
        Map<String, GrayRouterConfig> routes = new HashMap<>();
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        List<RouteRequest> requests = new ArrayList<>();
        for (int i = 0; i <= GrayRouterService.getMaxBatchSize(); i++) {
            requests.add(new RouteRequest("route" + i, "user", NAMESPACE, VERSION));
        }

        assertThrows(GrayRouterException.class, () -> service.batchRoute(requests));
    }

    @Test
    void testBatchPartialSuccess() {
        Map<String, Integer> percentages = new HashMap<>();
        percentages.put("blue", 10000);

        Map<String, GrayRouterConfig> routes = new HashMap<>();
        routes.put("existing_route", new GrayRouterConfig(
                "existing_route", NAMESPACE, VERSION, SALT,
                percentages, null, null, "blue"
        ));
        service.loadSnapshot(new GrayRouterSnapshot(NAMESPACE, VERSION, routes));

        List<RouteRequest> requests = List.of(
                new RouteRequest("existing_route", "user1", NAMESPACE, VERSION),
                new RouteRequest("nonexistent_route", "user2", NAMESPACE, VERSION),
                new RouteRequest("existing_route", "user3", NAMESPACE, VERSION)
        );
        BatchRouteResult result = service.batchRoute(requests);

        assertFalse(result.allSuccess());
        assertEquals(2, result.successCount());
        assertEquals(1, result.errorCount());
    }
}
