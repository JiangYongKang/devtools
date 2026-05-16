package com.devtools.depcmatrix.test;

import com.devtools.depcmatrix.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class DepcMatrixControllerTest {

    private DepcMatrixController controller;

    @BeforeEach
    void setUp() {
        DepcMatrixService service = new DepcMatrixService();
        controller = new DepcMatrixController(service);
    }

    @Test
    void testRegisterEndpoint() {
        DepcMatrixController.RegisterRequest request =
                new DepcMatrixController.RegisterRequest(
                        "spring-core",
                        Arrays.asList("[1.0.0, 2.0.0]", "[2.0.1, 3.0.0]"),
                        "2024.q1",
                        "user1",
                        0L,
                        null,
                        null
                );

        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.RegisterResponse>> response =
                controller.register(request);

        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertEquals("spring-core", response.getBody().getData().componentId());
        assertEquals(2, response.getBody().getData().rangeCount());
    }

    @Test
    void testRegisterInvalidSemVer() {
        DepcMatrixController.RegisterRequest request =
                new DepcMatrixController.RegisterRequest(
                        "spring-core",
                        Arrays.asList("[invalid, invalid]"),
                        "2024.q1",
                        "user1",
                        0L,
                        null,
                        null
                );

        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.RegisterResponse>> response =
                controller.register(request);

        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertNotNull(response.getBody().getErrorCode());
    }

    @Test
    void testQueryEndpoint() {
        DepcMatrixController.RegisterRequest registerRequest =
                new DepcMatrixController.RegisterRequest(
                        "spring-core",
                        Arrays.asList("[1.0.0, 2.0.0]"),
                        "2024.q1",
                        "user1",
                        0L,
                        null,
                        null
                );
        controller.register(registerRequest);

        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.QueryApiResponse>> response =
                controller.query("spring-core", "1.5.0");

        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertTrue(response.getBody().getData().componentFound());
        assertTrue(response.getBody().getData().versionVerified());
    }

    @Test
    void testQueryNotFound() {
        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.QueryApiResponse>> response =
                controller.query("unknown-lib", "1.0.0");

        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertFalse(response.getBody().getData().componentFound());
        assertFalse(response.getBody().getData().versionVerified());
    }

    @Test
    void testIncompatiblePairEndpoint() {
        DepcMatrixController.IncompatibleRequest request =
                new DepcMatrixController.IncompatibleRequest(
                        "spring-core",
                        "[1.0.0, 2.0.0]",
                        "log4j",
                        "[1.2.0, 1.3.0]",
                        "Upgrade to log4j 2.x",
                        "CVE-2021-44228"
                );

        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.IncompatibleResponse>> response =
                controller.addIncompatible(request);

        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertTrue(response.getBody().getData().added());
    }

    @Test
    void testBatchQueryEndpoint() {
        DepcMatrixController.RegisterRequest registerRequest1 =
                new DepcMatrixController.RegisterRequest(
                        "spring-core",
                        Arrays.asList("[1.0.0, 3.0.0]"),
                        "2024.q1",
                        "user1",
                        0L,
                        null,
                        null
                );
        controller.register(registerRequest1);

        DepcMatrixController.RegisterRequest registerRequest2 =
                new DepcMatrixController.RegisterRequest(
                        "log4j",
                        Arrays.asList("[1.0.0, 2.0.0]"),
                        "2024.q1",
                        "user1",
                        0L,
                        null,
                        null
                );
        controller.register(registerRequest2);

        DepcMatrixController.IncompatibleRequest incompatibleRequest =
                new DepcMatrixController.IncompatibleRequest(
                        "spring-core",
                        "[1.5.0, 2.5.0]",
                        "log4j",
                        "[1.2.0, 1.3.0]",
                        "Upgrade to log4j 2.x",
                        null
                );
        controller.addIncompatible(incompatibleRequest);

        Map<String, String> versions = new HashMap<>();
        versions.put("spring-core", "2.0.0");
        versions.put("log4j", "1.2.5");

        DepcMatrixController.BatchQueryRequest batchRequest =
                new DepcMatrixController.BatchQueryRequest(versions);

        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.BatchQueryApiResponse>> response =
                controller.batchQuery(batchRequest);

        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertFalse(response.getBody().getData().allCompatible());
        assertFalse(response.getBody().getData().incompatibilityWarnings().isEmpty());
    }

    @Test
    void testMergeEndpoint() {
        DepcMatrixController.RegisterRequest registerRequest =
                new DepcMatrixController.RegisterRequest(
                        "spring-core",
                        Arrays.asList("[1.0.0, 2.0.0]"),
                        "2024.q1",
                        "user1",
                        0L,
                        null,
                        null
                );
        controller.register(registerRequest);

        DepcMatrixController.MergeRequest mergeRequest =
                new DepcMatrixController.MergeRequest(
                        "spring-core",
                        Arrays.asList("[2.0.1, 3.0.0]"),
                        "user2",
                        1L
                );

        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.MergeApiResponse>> response =
                controller.merge(mergeRequest);

        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertEquals(2, response.getBody().getData().newVersion());
        assertEquals(2, response.getBody().getData().mergedRanges().size());
    }

    @Test
    void testMergeVersionConflict() {
        DepcMatrixController.RegisterRequest registerRequest =
                new DepcMatrixController.RegisterRequest(
                        "spring-core",
                        Arrays.asList("[1.0.0, 2.0.0]"),
                        "2024.q1",
                        "user1",
                        0L,
                        null,
                        null
                );
        controller.register(registerRequest);

        DepcMatrixController.MergeRequest mergeRequest =
                new DepcMatrixController.MergeRequest(
                        "spring-core",
                        Arrays.asList("[2.0.1, 3.0.0]"),
                        "user2",
                        999L
                );

        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.MergeApiResponse>> response =
                controller.merge(mergeRequest);

        assertNotNull(response.getBody());
        assertFalse(response.getBody().isSuccess());
        assertEquals("VERSION_CONFLICT", response.getBody().getErrorCode());
    }

    @Test
    void testExportEndpoint() {
        for (int i = 0; i < 5; i++) {
            DepcMatrixController.RegisterRequest request =
                    new DepcMatrixController.RegisterRequest(
                            "lib-" + i,
                            Arrays.asList("[1.0.0, 2.0.0]"),
                            "2024.q1",
                            "user",
                            0L,
                            null,
                            null
                    );
            controller.register(request);
        }

        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.ExportApiResponse>> response =
                controller.export(10, "JSON");

        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertEquals(5, response.getBody().getData().rows().size());
        assertFalse(response.getBody().getData().truncated());
    }

    @Test
    void testExportTruncated() {
        for (int i = 0; i < 20; i++) {
            DepcMatrixController.RegisterRequest request =
                    new DepcMatrixController.RegisterRequest(
                            "lib-" + i,
                            Arrays.asList("[1.0.0, 2.0.0]"),
                            "2024.q1",
                            "user",
                            0L,
                            null,
                            null
                    );
            controller.register(request);
        }

        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.ExportApiResponse>> response =
                controller.export(5, "JSON");

        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertTrue(response.getBody().getData().truncated());
        assertEquals(5, response.getBody().getData().rows().size());
    }

    @Test
    void testConfigEndpoint() {
        ResponseEntity<DepcMatrixApiResponse<DepcMatrixController.ConfigResponse>> response =
                controller.config();

        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertNotNull(response.getBody().getData());
        assertEquals(1, response.getBody().getData().matrixVersion());
        assertEquals(50, response.getBody().getData().maxRangesPerComponent());
        assertEquals(500, response.getBody().getData().maxIncompatiblePairs());
        assertEquals(1000, response.getBody().getData().maxExportRows());
    }
}
