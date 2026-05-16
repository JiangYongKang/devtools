package com.devtools.healthaggregate.test;

import com.devtools.healthaggregate.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class HealthAggregateBoundaryTest {

    private final HealthAggregateService service = new HealthAggregateService();

    @Test
    public void testSingleItemTimeout() {
        service.registerProbe(DependencyType.CUSTOM, new HealthProbe() {
            @Override
            public HealthCheckItemResult probe(HealthCheckItem item) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return HealthCheckItemResult.healthy(item.id(), item.type(), 500L);
            }
        });

        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("slow1", DependencyType.CUSTOM, "slow://endpoint", null, 100, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 1, 2000, false);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(1, result.timeoutCount());
        assertEquals(HealthCheckStatus.UNHEALTHY, result.overallStatus());
    }

    @Test
    public void testMixedHealthStatus() {
        service.registerProbe(DependencyType.CUSTOM, new HealthProbe() {
            private int callCount = 0;

            @Override
            public HealthCheckItemResult probe(HealthCheckItem item) {
                callCount++;
                if (callCount == 1) {
                    return HealthCheckItemResult.healthy(item.id(), item.type(), 10L);
                } else {
                    return HealthCheckItemResult.unhealthy(item.id(), item.type(), 20L,
                            "CONNECTION_FAILED", "Database connection refused");
                }
            }
        });

        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("healthy1", DependencyType.CUSTOM, "endpoint1", null, null, null),
                new HealthCheckItem("unhealthy1", DependencyType.CUSTOM, "endpoint2", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 2, 2000, false);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(HealthCheckStatus.UNHEALTHY, result.overallStatus());
        assertEquals(1, result.healthyCount());
        assertEquals(1, result.unhealthyCount());
        assertEquals(2, result.totalChecked());
    }

    @Test
    public void testErrorMaskingEnabled() {
        service.registerProbe(DependencyType.CUSTOM, new HealthProbe() {
            @Override
            public HealthCheckItemResult probe(HealthCheckItem item) {
                return HealthCheckItemResult.unhealthy(item.id(), item.type(), 10L,
                        "AUTH_FAILED", "Failed to connect with password=secret123");
            }
        });

        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("secret1", DependencyType.CUSTOM, "endpoint", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 1, 2000, true);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(1, result.unhealthyCount());
    }

    @Test
    public void testMaxConcurrency() {
        List<HealthCheckItem> items = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            items.add(new HealthCheckItem("item" + i, DependencyType.DATABASE, "endpoint" + i, null, null, null));
        }

        HealthCheckRequest request = new HealthCheckRequest(items, 10000, 32, 2000, false);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(10, result.healthyCount());
        assertEquals(10, result.totalChecked());
    }

    @Test
    public void testItemTimeoutLessThanGlobal() {
        service.registerProbe(DependencyType.CUSTOM, new HealthProbe() {
            @Override
            public HealthCheckItemResult probe(HealthCheckItem item) {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return HealthCheckItemResult.healthy(item.id(), item.type(), 300L);
            }
        });

        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("fast1", DependencyType.CUSTOM, "endpoint1", null, 500, null),
                new HealthCheckItem("slow1", DependencyType.CUSTOM, "endpoint2", null, 100, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 2, 2000, false);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(1, result.healthyCount());
        assertEquals(1, result.timeoutCount());
    }

    @Test
    public void testConcurrentExecutionPerformance() {
        service.registerProbe(DependencyType.CUSTOM, new HealthProbe() {
            @Override
            public HealthCheckItemResult probe(HealthCheckItem item) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return HealthCheckItemResult.healthy(item.id(), item.type(), 50L);
            }
        });

        List<HealthCheckItem> items = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            items.add(new HealthCheckItem("item" + i, DependencyType.CUSTOM, "endpoint" + i, null, null, null));
        }

        long startTime = System.currentTimeMillis();
        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 5, 2000, false);
        HealthCheckResult result = service.aggregate(request);
        long totalTime = System.currentTimeMillis() - startTime;

        assertEquals(5, result.healthyCount());
        assertTrue(totalTime < 300, "Should run concurrently, but took " + totalTime + "ms");
    }

    @Test
    public void testDegradedStatusWithSuggestedLevel() {
        service.registerProbe(DependencyType.CUSTOM, new HealthProbe() {
            @Override
            public HealthCheckItemResult probe(HealthCheckItem item) {
                return new HealthCheckItemResult(item.id(), item.type(), HealthCheckStatus.DEGRADED,
                        100L, "SLOW_RESPONSE", "Response time exceeds threshold",
                        null, 2, null);
            }
        });

        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("degraded1", DependencyType.CUSTOM, "endpoint", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 1, 2000, false);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(HealthCheckStatus.DEGRADED, result.overallStatus());
        assertEquals(2, result.suggestedDegradeLevel());
    }
}
