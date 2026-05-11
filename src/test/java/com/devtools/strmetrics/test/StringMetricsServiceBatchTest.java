package com.devtools.strmetrics.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.strmetrics.StringMetricsBatchRequest;
import com.devtools.strmetrics.StringMetricsBatchResult;
import com.devtools.strmetrics.StringMetricsException;
import com.devtools.strmetrics.StringMetricsRequest;
import com.devtools.strmetrics.StringMetricsService;

class StringMetricsServiceBatchTest {

    private StringMetricsService service;

    @BeforeEach
    void setUp() {
        service = new StringMetricsService();
    }

    @Test
    void testBatchSuccess() {
        StringMetricsBatchRequest request = new StringMetricsBatchRequest(
                List.of(
                        StringMetricsRequest.fromText("Hello"),
                        StringMetricsRequest.fromText("你好"),
                        StringMetricsRequest.fromText("line1\nline2")
                ),
                null,
                false
        );

        StringMetricsBatchResult result = service.batchMeasure(request);

        assertTrue(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals(3, result.items().size());

        assertEquals(5, result.items().get(0).result().codePointCount());
        assertEquals(2, result.items().get(1).result().codePointCount());
        assertEquals(2, result.items().get(2).result().lineCount());
    }

    @Test
    void testBatchWithFailuresNoFailFast() {
        StringMetricsBatchRequest request = new StringMetricsBatchRequest(
                List.of(
                        StringMetricsRequest.fromText("Hello"),
                        StringMetricsRequest.fromText("test", "INVALID-CHARSET"),
                        StringMetricsRequest.fromText("World")
                ),
                null,
                false
        );

        StringMetricsBatchResult result = service.batchMeasure(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals("UNSUPPORTED_CHARSET", result.items().get(1).errorCode());
        assertTrue(result.items().get(2).success());
    }

    @Test
    void testBatchFailFast() {
        StringMetricsBatchRequest request = new StringMetricsBatchRequest(
                List.of(
                        StringMetricsRequest.fromText("Hello"),
                        StringMetricsRequest.fromText("test", "INVALID-CHARSET"),
                        StringMetricsRequest.fromText("World")
                ),
                null,
                true
        );

        StringMetricsBatchResult result = service.batchMeasure(request);

        assertFalse(result.success());
        assertEquals(2, result.items().size());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
    }

    @Test
    void testBatchNullItem() {
        List<StringMetricsRequest> items = new ArrayList<>();
        items.add(StringMetricsRequest.fromText("Hello"));
        items.add(null);
        items.add(StringMetricsRequest.fromText("World"));

        StringMetricsBatchRequest request = new StringMetricsBatchRequest(
                items,
                null,
                false
        );

        StringMetricsBatchResult result = service.batchMeasure(request);

        assertFalse(result.success());
        assertEquals(3, result.items().size());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals("BATCH_ITEM_NULL", result.items().get(1).errorCode());
    }

    @Test
    void testBatchTooManyItems() {
        List<StringMetricsRequest> items = new java.util.ArrayList<>();
        for (int i = 0; i < 150; i++) {
            items.add(StringMetricsRequest.fromText("test" + i));
        }

        StringMetricsBatchRequest request = new StringMetricsBatchRequest(items, null, false);

        StringMetricsException e = assertThrows(StringMetricsException.class, () -> service.batchMeasure(request));
        assertEquals("BATCH_TOO_LARGE", e.getErrorCode());
    }

    @Test
    void testBatchEmpty() {
        StringMetricsBatchRequest request = new StringMetricsBatchRequest(
                List.of(),
                null,
                false
        );

        StringMetricsBatchResult result = service.batchMeasure(request);

        assertTrue(result.success());
        assertEquals(0, result.totalCount());
        assertEquals(0, result.successCount());
        assertEquals(0, result.failureCount());
    }

    @Test
    void testBatchNullRequest() {
        StringMetricsException e = assertThrows(StringMetricsException.class, () -> service.batchMeasure(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBatchNullItems() {
        StringMetricsBatchRequest request = new StringMetricsBatchRequest(null, null, false);
        StringMetricsException e = assertThrows(StringMetricsException.class, () -> service.batchMeasure(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }
}
