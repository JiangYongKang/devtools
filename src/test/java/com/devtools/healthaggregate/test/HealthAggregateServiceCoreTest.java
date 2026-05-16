package com.devtools.healthaggregate.test;

import com.devtools.healthaggregate.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class HealthAggregateServiceCoreTest {

    private final HealthAggregateService service = new HealthAggregateService();

    @Test
    public void testAllHealthy() {
        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("db1", DependencyType.DATABASE, "jdbc:mysql://localhost:3306", null, null, null),
                new HealthCheckItem("cache1", DependencyType.CACHE, "redis://localhost:6379", null, null, null),
                new HealthCheckItem("http1", DependencyType.HTTP, "https://api.example.com", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 4, 2000, false);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(HealthCheckStatus.HEALTHY, result.overallStatus());
        assertEquals(3, result.totalChecked());
        assertEquals(3, result.healthyCount());
        assertEquals(0, result.unhealthyCount());
        assertEquals(0, result.timeoutCount());
        assertEquals(0, result.skippedCount());
        assertNotNull(result.totalLatencyMs());
        assertTrue(result.totalLatencyMs() > 0);
    }

    @Test
    public void testEmptyDependencies() {
        HealthCheckRequest request = new HealthCheckRequest(List.of(), 5000, 4, 2000, false);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(HealthCheckStatus.SKIPPED, result.overallStatus());
        assertEquals("No dependencies to check", result.emptyReason());
        assertEquals(0, result.totalChecked());
    }

    @Test
    public void testSkippedItem() {
        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("db1", DependencyType.DATABASE, "jdbc:mysql://localhost:3306", null, null, false),
                new HealthCheckItem("cache1", DependencyType.CACHE, "redis://localhost:6379", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 4, 2000, false);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(1, result.skippedCount());
        assertEquals(1, result.healthyCount());
        assertEquals(2, result.totalChecked());
    }

    @Test
    public void testNullRequestThrowsException() {
        HealthAggregateException exception = assertThrows(HealthAggregateException.class, () -> {
            service.aggregate(null);
        });

        assertEquals("NULL_REQUEST", exception.getErrorCode());
    }

    @Test
    public void testInvalidItemId() {
        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("", DependencyType.DATABASE, "jdbc:mysql://localhost:3306", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 4, 2000, false);

        HealthAggregateException exception = assertThrows(HealthAggregateException.class, () -> {
            service.aggregate(request);
        });

        assertEquals("INVALID_ITEM_ID", exception.getErrorCode());
    }

    @Test
    public void testNullDependencyType() {
        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("db1", null, "jdbc:mysql://localhost:3306", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 4, 2000, false);

        HealthAggregateException exception = assertThrows(HealthAggregateException.class, () -> {
            service.aggregate(request);
        });

        assertEquals("NULL_DEPENDENCY_TYPE", exception.getErrorCode());
    }

    @Test
    public void testInvalidGlobalTimeout() {
        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("db1", DependencyType.DATABASE, "jdbc:mysql://localhost:3306", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 50, 4, 2000, false);

        HealthAggregateException exception = assertThrows(HealthAggregateException.class, () -> {
            service.aggregate(request);
        });

        assertEquals("INVALID_GLOBAL_TIMEOUT", exception.getErrorCode());
    }

    @Test
    public void testUnregisteredProbeType() {
        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("mq1", DependencyType.MESSAGE_QUEUE, "amqp://localhost:5672", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 4, 2000, false);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(1, result.skippedCount());
        assertEquals(HealthCheckStatus.SKIPPED, result.overallStatus());
    }

    @Test
    public void testCustomProbeRegistration() {
        service.registerProbe(DependencyType.MESSAGE_QUEUE, new HealthProbe() {
            @Override
            public HealthCheckItemResult probe(HealthCheckItem item) {
                return HealthCheckItemResult.healthy(item.id(), item.type(), 15L);
            }
        });

        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("mq1", DependencyType.MESSAGE_QUEUE, "amqp://localhost:5672", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 4, 2000, false);
        HealthCheckResult result = service.aggregate(request);

        assertEquals(1, result.healthyCount());
        assertEquals(HealthCheckStatus.HEALTHY, result.overallStatus());
    }
}
