package com.devtools.reqtrace;

import java.util.HashMap;
import java.util.Map;

public final class TraceHeaderExtractor {

    /**
     * traceId 透传优先级：Otel traceparent > X-Trace-Id > x-amzn-trace-id > trace-id > request-id。
     *
     * <p>最坏情况头扫描线性上界：最多扫描 5 个候选头名，不区分大小写匹配。
     */
    private static final String[] PRIORITY_TRACE_ID_HEADERS = {
            ReqTraceConfig.OTEL_TRACEPARENT_HEADER,
            ReqTraceConfig.TRACE_ID_HEADER,
            "x-amzn-trace-id",
            "trace-id",
            "request-id"
    };

    private TraceHeaderExtractor() {}

    /**
     * 从请求头中提取追踪标识，缺失时本地派生；非法输入直接拒绝。
     *
     * <p>线程可见性：纯函数，线程安全，无状态。
     *
     * <p>子线程继承策略：不适用，返回独立上下文对象。
     *
     * <p>最坏情况头扫描线性上界：最多 5 个候选头名，每个头名做大小写匹配。
     *
     * <p>拒绝语义：非法长度或非法字符集直接抛出异常，不静默降级为本地派生。
     *
     * @param headers 请求头映射
     * @return 提取或派生的 TraceContext
     * @throws ReqTraceException 长度越界或字符集非法
     */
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

    /**
     * 将 TraceContext 转换为响应头映射，含 Otel traceparent 兼容。
     *
     * <p>线程可见性：纯函数，线程安全。
     *
     * <p>子线程继承策略：不适用。
     *
     * <p>风险段：Otel 兼容为切片（不解析 tracestate，版本号硬编码为 00），见 DOC_061.md 风险段。
     *
     * @param context 上下文
     * @return 响应头映射（可能空）
     */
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

    /**
     * 本地派生上下文：traceId/spanId 均由 UUID 生成，nestingDepth=0。
     */
    private static TraceContext createLocalContext() {
        return TraceContext.builder()
                .traceId(TraceContext.generateTraceId())
                .spanId(TraceContext.generateSpanId())
                .nestingDepth(0)
                .build();
    }

    /**
     * 按优先级从 headers 中提取 traceId；对 Otel traceparent 解析 trace-id 部分。
     *
     * <p>最坏情况头扫描线性上界：5 个候选头名，忽略大小写。
     */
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

    /**
     * 提取 spanId：优先 X-Span-Id，忽略大小写。
     */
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

    /**
     * 提取 parentSpanId：严格匹配 X-Parent-Span-Id。
     */
    private static String extractParentSpanId(Map<String, String> headers) {
        String value = headers.get(ReqTraceConfig.PARENT_SPAN_ID_HEADER);
        if (value != null) {
            return value.trim();
        }
        return null;
    }

    /**
     * 解析 Otel traceparent：格式 00-<traceId(32)>-<spanId(16)>-<flags>。
     */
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

    /**
     * 构造 Otel traceparent 响应头（切片兼容）。
     *
     * <p>风险段：版本号硬编码为 00，不处理非 00 版本；tracestate 未处理。
     */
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

    /**
     * 校验 traceId，非法直接抛出异常（拒绝语义）。
     */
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

    /**
     * 校验 spanId，非法直接抛出异常。
     */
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
