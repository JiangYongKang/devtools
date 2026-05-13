package com.devtools.reqtrace.test;

import com.devtools.reqtrace.ReqTraceConfig;
import com.devtools.reqtrace.ReqTraceException;
import com.devtools.reqtrace.ReqTraceRequest;
import com.devtools.reqtrace.ReqTraceResult;
import com.devtools.reqtrace.ReqTraceService;
import com.devtools.reqtrace.TraceContext;
import com.devtools.reqtrace.TraceContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ReqTraceServiceSuccessTest {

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
    void testLocalGenerateNoHeaders() {
        ReqTraceRequest request = new ReqTraceRequest(null);
        ReqTraceResult result = service.extract(request);

        assertNotNull(result.traceId());
        assertNotNull(result.spanId());
        assertNotNull(result.shortTraceId());
        assertEquals(0, result.nestingDepth());
        assertTrue(TraceContext.isValidTraceId(result.traceId()));
        assertTrue(TraceContext.isValidSpanId(result.spanId()));
        assertEquals(8, result.shortTraceId().length());
    }

    @Test
    void testTransmitExistingTraceId() {
        String existingTraceId = "abcdef0123456789abcdef0123456789";
        String existingSpanId = "0123456789abcdef";
        Map<String, String> headers = new HashMap<>();
        headers.put(ReqTraceConfig.TRACE_ID_HEADER, existingTraceId);
        headers.put(ReqTraceConfig.SPAN_ID_HEADER, existingSpanId);

        ReqTraceRequest request = new ReqTraceRequest(headers);
        ReqTraceResult result = service.extract(request);

        assertEquals(existingTraceId, result.traceId());
        assertEquals(existingSpanId, result.spanId());
        assertNotNull(result.responseHeaders());
        assertEquals(existingTraceId, result.responseHeaders().get(ReqTraceConfig.TRACE_ID_HEADER));
        assertEquals(existingSpanId, result.responseHeaders().get(ReqTraceConfig.SPAN_ID_HEADER));
    }

    @Test
    void testTransmitOtelTraceparent() {
        String traceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        String spanId = "00f067aa0ba902b7";
        Map<String, String> headers = new HashMap<>();
        headers.put(ReqTraceConfig.OTEL_TRACEPARENT_HEADER, "00-" + traceId + "-" + spanId + "-01");

        ReqTraceRequest request = new ReqTraceRequest(headers);
        ReqTraceResult result = service.extract(request);

        assertEquals(traceId, result.traceId());
    }

    @Test
    void testShortTraceIdTrimmed() {
        String traceId = "a".repeat(32);
        Map<String, String> headers = new HashMap<>();
        headers.put(ReqTraceConfig.TRACE_ID_HEADER, traceId);

        ReqTraceRequest request = new ReqTraceRequest(headers);
        ReqTraceResult result = service.extract(request);

        assertEquals(8, result.shortTraceId().length());
        assertEquals(traceId.substring(0, 8), result.shortTraceId());
    }

    @Test
    void testNestedHandoffMaintainsTraceId() {
        ReqTraceResult outer = service.extract(new ReqTraceRequest(null));
        String outerTraceId = outer.traceId();

        TraceContextHolder.push(TraceContext.builder()
                .traceId(outerTraceId)
                .spanId(TraceContext.generateSpanId())
                .nestingDepth(1)
                .build());

        ReqTraceResult inner = service.nestedHandoffTest();

        assertEquals(outerTraceId, inner.traceId());
        assertNotEquals(outer.spanId(), inner.spanId());
        assertNotNull(inner.parentSpanId());
        assertTrue(inner.nestingDepth() >= 1);

        TraceContextHolder.pop();
    }

    @Test
    void testAttributeMethod() {
        TraceContext ctx = TraceContext.builder()
                .traceId("abc")
                .spanId("def")
                .attribute("k1", "v1")
                .attribute("k2", "v2")
                .build();

        Map<String, String> attrs = ctx.attributes();
        assertEquals("v1", attrs.get("k1"));
        assertEquals("v2", attrs.get("k2"));
        assertEquals(2, attrs.size());

        attrs.put("k3", "v3");
        Map<String, String> original = ctx.attributes();
        assertNull(original.get("k3"));
    }

    @Test
    void testAttributesMapMethod() {
        Map<String, String> input = new HashMap<>();
        input.put("a", "1");
        input.put("b", "2");

        TraceContext ctx = TraceContext.builder()
                .traceId("t")
                .spanId("s")
                .attributes(input)
                .build();

        assertEquals("1", ctx.attributes().get("a"));
        assertEquals("2", ctx.attributes().get("b"));

        input.put("c", "3");
        assertNull(ctx.attributes().get("c"));
    }
}
