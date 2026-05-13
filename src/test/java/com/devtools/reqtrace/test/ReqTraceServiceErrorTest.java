package com.devtools.reqtrace.test;

import com.devtools.reqtrace.ReqTraceConfig;
import com.devtools.reqtrace.ReqTraceException;
import com.devtools.reqtrace.ReqTraceRequest;
import com.devtools.reqtrace.ReqTraceService;
import com.devtools.reqtrace.TraceContext;
import com.devtools.reqtrace.TraceContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ReqTraceServiceErrorTest {

    private ReqTraceService service;

    @BeforeEach
    void setUp() {
        service = new ReqTraceService();
        TraceContextHolder.clear();
    }

    @AfterEach
    void tearDown() {
        TraceContextHolder.clear();
    }

    @Test
    void testNullRequestThrows() {
        ReqTraceException ex = assertThrows(ReqTraceException.class, () -> service.extract(null));
        assertEquals(ReqTraceConfig.ERROR_NULL_REQUEST, ex.getErrorCode());
    }

    @Test
    void testIllegalLengthTraceId() {
        String longId = "a".repeat(ReqTraceConfig.MAX_TRACE_ID_LENGTH + 1);
        Map<String, String> headers = new HashMap<>();
        headers.put(ReqTraceConfig.TRACE_ID_HEADER, longId);
        ReqTraceRequest request = new ReqTraceRequest(headers);

        ReqTraceException ex = assertThrows(ReqTraceException.class, () -> service.extract(request));
        assertEquals(ReqTraceConfig.ERROR_ILLEGAL_LENGTH, ex.getErrorCode());
    }

    @Test
    void testIllegalLengthSpanId() {
        String longSpan = "a".repeat(ReqTraceConfig.MAX_SPAN_ID_LENGTH + 1);
        Map<String, String> headers = new HashMap<>();
        headers.put(ReqTraceConfig.TRACE_ID_HEADER, "valid123");
        headers.put(ReqTraceConfig.SPAN_ID_HEADER, longSpan);
        ReqTraceRequest request = new ReqTraceRequest(headers);

        ReqTraceException ex = assertThrows(ReqTraceException.class, () -> service.extract(request));
        assertEquals(ReqTraceConfig.ERROR_ILLEGAL_LENGTH, ex.getErrorCode());
    }

    @Test
    void testIllegalCharsetTraceId() {
        Map<String, String> headers = new HashMap<>();
        headers.put(ReqTraceConfig.TRACE_ID_HEADER, "invalid id with spaces");
        ReqTraceRequest request = new ReqTraceRequest(headers);

        ReqTraceException ex = assertThrows(ReqTraceException.class, () -> service.extract(request));
        assertEquals(ReqTraceConfig.ERROR_ILLEGAL_CHARSET, ex.getErrorCode());
    }

    @Test
    void testHeadersOverflow() {
        Map<String, String> headers = new HashMap<>();
        for (int i = 0; i < ReqTraceConfig.MAX_HEADERS_COUNT + 1; i++) {
            headers.put("header-" + i, "value-" + i);
        }
        ReqTraceRequest request = new ReqTraceRequest(headers);

        ReqTraceException ex = assertThrows(ReqTraceException.class, () -> service.extract(request));
        assertEquals(ReqTraceConfig.ERROR_HEADERS_OVERFLOW, ex.getErrorCode());
    }

    @Test
    void testNestingOverflow() {
        for (int i = 0; i < ReqTraceConfig.MAX_NESTING_DEPTH; i++) {
            TraceContextHolder.push(TraceContext.builder()
                    .traceId("trace-" + i)
                    .spanId("span-" + i)
                    .nestingDepth(i)
                    .build());
        }

        ReqTraceException ex = assertThrows(ReqTraceException.class, () ->
                TraceContextHolder.push(TraceContext.builder()
                        .traceId("overflow")
                        .spanId("overflow")
                        .nestingDepth(ReqTraceConfig.MAX_NESTING_DEPTH)
                        .build())
        );
        assertEquals(ReqTraceConfig.ERROR_NESTING_OVERFLOW, ex.getErrorCode());

        TraceContextHolder.clear();
    }

    @Test
    void testClearDetectsLeak() {
        TraceContextHolder.push(TraceContext.builder()
                .traceId("leaked")
                .spanId("leaked")
                .nestingDepth(0)
                .build());
        assertEquals(1, TraceContextHolder.depth());

        TraceContextHolder.clear();
        assertEquals(0, TraceContextHolder.depth());
        assertNull(TraceContextHolder.current());
    }
}
