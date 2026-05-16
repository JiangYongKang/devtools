package com.devtools.healthaggregate.test;

import com.devtools.healthaggregate.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class HealthAggregateControllerTest {

    private final HealthAggregateService service = new HealthAggregateService();
    private final HealthAggregateController controller = new HealthAggregateController(service);

    @Test
    public void testCheckEndpointSuccess() {
        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("db1", DependencyType.DATABASE, "jdbc:mysql://localhost:3306", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 4, 2000, false);
        ResponseEntity<HealthAggregateController.ApiResponse<HealthCheckResult>> response =
                controller.check(request);

        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data());
        assertEquals(HealthCheckStatus.HEALTHY, response.getBody().data().overallStatus());
    }

    @Test
    public void testCheckEndpointWithError() {
        HealthCheckRequest request = new HealthCheckRequest(null, 50, 4, 2000, false);

        ResponseEntity<HealthAggregateController.ApiResponse<HealthCheckResult>> response =
                controller.check(request);

        assertEquals(400, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().success());
        assertNotNull(response.getBody().errorCode());
        assertNotNull(response.getBody().errorMessage());
    }

    @Test
    public void testCheckEndpointWithEmptyDependencies() {
        HealthCheckRequest request = new HealthCheckRequest(List.of(), 5000, 4, 2000, false);

        ResponseEntity<HealthAggregateController.ApiResponse<HealthCheckResult>> response =
                controller.check(request);

        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertNotNull(response.getBody().data());
        assertEquals(HealthCheckStatus.SKIPPED, response.getBody().data().overallStatus());
    }

    @Test
    public void testCheckEndpointWithMixedStatus() {
        service.registerProbe(DependencyType.CUSTOM, new HealthProbe() {
            private int callCount = 0;

            @Override
            public HealthCheckItemResult probe(HealthCheckItem item) {
                callCount++;
                if (callCount == 1) {
                    return HealthCheckItemResult.healthy(item.id(), item.type(), 10L);
                } else {
                    return HealthCheckItemResult.unhealthy(item.id(), item.type(), 20L,
                            "ERROR", "Something went wrong");
                }
            }
        });

        List<HealthCheckItem> items = List.of(
                new HealthCheckItem("healthy", DependencyType.CUSTOM, "endpoint1", null, null, null),
                new HealthCheckItem("unhealthy", DependencyType.CUSTOM, "endpoint2", null, null, null)
        );

        HealthCheckRequest request = new HealthCheckRequest(items, 5000, 2, 2000, false);
        ResponseEntity<HealthAggregateController.ApiResponse<HealthCheckResult>> response =
                controller.check(request);

        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().success());
        assertEquals(HealthCheckStatus.UNHEALTHY, response.getBody().data().overallStatus());
    }

    @Test
    public void testApiResponseRecord() {
        HealthCheckResult mockResult = HealthCheckResult.empty("Test");

        HealthAggregateController.ApiResponse<HealthCheckResult> successResponse =
                HealthAggregateController.ApiResponse.success(mockResult);
        assertTrue(successResponse.success());
        assertNotNull(successResponse.data());
        assertNull(successResponse.errorCode());
        assertNull(successResponse.errorMessage());

        HealthAggregateController.ApiResponse<HealthCheckResult> errorResponse =
                HealthAggregateController.ApiResponse.error("TEST_ERROR", "Test error message");
        assertFalse(errorResponse.success());
        assertNull(errorResponse.data());
        assertEquals("TEST_ERROR", errorResponse.errorCode());
        assertEquals("Test error message", errorResponse.errorMessage());
    }
}
