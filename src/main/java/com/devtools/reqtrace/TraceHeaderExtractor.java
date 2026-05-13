package com.devtools.reqtrace;

import java.util.HashMap;
import java.util.Map;

public final class TraceHeaderExtractor {

    private static final String[] PRIORITY_TRACE_ID_HEADERS = {
            ReqTraceConfig.OTEL_TRACEPARENT_HEADER,
            ReqTraceConfig.TRACE_ID_HEADER,
            "x-amzn-trace-id",
            "trace-id",
            "request-id"
    };

    private TraceHeaderExtractor() {}

    public static TraceContext extractOrCreate(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return createLocalContext();
        }

        String traceId = extractTraceId(headers);
        String spanId = extractSpanId(headers);
        String parentSpanId = extractParentSpanId(headers);

        if (traceId == null) {
            return createLocalContext();
        }

        validateTraceId(traceId);
        if (spanId != null) {
            validateSpanId(spanId);
        }
        if (parentSpanId != null) {
            validateSpanId(parentSpanId);
        }

        return TraceContext.builder()
                .traceId(traceId)
                .spanId(spanId != null ? spanId : TraceContext.generateSpanId())
                .parentSpanId(parentSpanId)
                .nestingDepth(0)
                .build();
    }

    public static Map<String, String> toHeaders(TraceContext context) {
        Map<String, String> headers = new HashMap<>();
        if (context == null) {
            return headers;
        }

        headers.put(ReqTraceConfig.TRACE_ID_HEADER, context.traceId());
        headers.put(ReqTraceConfig.SPAN_ID_HEADER, context.spanId());
        if (context.parentSpanId() != null) {
            headers.put(ReqTraceConfig.PARENT_SPAN_ID_HEADER, context.parentSpanId());
        }

        String otelHeader = toOtelTraceparent(context);
        if (otelHeader != null) {
            headers.put(ReqTraceConfig.OTEL_TRACEPARENT_HEADER, otelHeader);
        }

        return headers;
    }

    private static TraceContext createLocalContext() {
        return TraceContext.builder()
                .traceId(TraceContext.generateTraceId())
                .spanId(TraceContext.generateSpanId())
                .nestingDepth(0)
                .build();
    }

    private static String extractTraceId(Map<String, String> headers) {
        for (String headerName : PRIORITY_TRACE_ID_HEADERS) {
            String value = headers.get(headerName);
            if (value == null) {
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    if (entry.getKey().equalsIgnoreCase(headerName)) {
                        value = entry.getValue();
                        break;
                    }
                }
            }
            if (value != null && !value.isEmpty()) {
                if (ReqTraceConfig.OTEL_TRACEPARENT_HEADER.equalsIgnoreCase(headerName)) {
                    String parsed = parseOtelTraceId(value);
                    if (parsed != null) {
                        return parsed;
                    }
                } else {
                    return value.trim();
                }
            }
        }
        return null;
    }

    private static String extractSpanId(Map<String, String> headers) {
        String value = headers.get(ReqTraceConfig.SPAN_ID_HEADER);
        if (value != null) {
            return value.trim();
        }
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (ReqTraceConfig.SPAN_ID_HEADER.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue().trim();
            }
        }
        return null;
    }

    private static String extractParentSpanId(Map<String, String> headers) {
        String value = headers.get(ReqTraceConfig.PARENT_SPAN_ID_HEADER);
        if (value != null) {
            return value.trim();
        }
        return null;
    }

    private static String parseOtelTraceId(String traceparent) {
        if (traceparent == null) {
            return null;
        }
        String[] parts = traceparent.trim().split("-");
        if (parts.length >= 3) {
            return parts[1];
        }
        return null;
    }

    private static String toOtelTraceparent(TraceContext context) {
        if (context == null || context.traceId() == null || context.spanId() == null) {
            return null;
        }
        String traceId = context.traceId().length() >= 32 ? context.traceId().substring(0, 32)
                : String.format("%1$32s", context.traceId()).replace(' ', '0');
        String spanId = context.spanId().length() >= 16 ? context.spanId().substring(0, 16)
                : String.format("%1$16s", context.spanId()).replace(' ', '0');
        return String.format("00-%s-%s-01", traceId, spanId);
    }

    private static void validateTraceId(String traceId) {
        if (!TraceContext.isValidTraceId(traceId)) {
            if (traceId.length() > ReqTraceConfig.MAX_TRACE_ID_LENGTH) {
                throw new ReqTraceException(ReqTraceConfig.ERROR_ILLEGAL_LENGTH,
                        "Trace ID length exceeds maximum " + ReqTraceConfig.MAX_TRACE_ID_LENGTH);
            }
            throw new ReqTraceException(ReqTraceConfig.ERROR_ILLEGAL_CHARSET,
                    "Trace ID contains invalid characters");
        }
    }

    private static void validateSpanId(String spanId) {
        if (!TraceContext.isValidSpanId(spanId)) {
            if (spanId.length() > ReqTraceConfig.MAX_SPAN_ID_LENGTH) {
                throw new ReqTraceException(ReqTraceConfig.ERROR_ILLEGAL_LENGTH,
                        "Span ID length exceeds maximum " + ReqTraceConfig.MAX_SPAN_ID_LENGTH);
            }
            throw new ReqTraceException(ReqTraceConfig.ERROR_ILLEGAL_CHARSET,
                    "Span ID contains invalid characters");
        }
    }
}
