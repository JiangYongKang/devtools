package com.devtools.reqtrace;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class ReqTraceService {

    public ReqTraceResult extract(ReqTraceRequest request) {
        if (request == null) {
            throw new ReqTraceException(ReqTraceConfig.ERROR_NULL_REQUEST, "Request cannot be null");
        }

        Map<String, String> headers = request.headers();
        if (headers != null && headers.size() > ReqTraceConfig.MAX_HEADERS_COUNT) {
            throw new ReqTraceException(ReqTraceConfig.ERROR_HEADERS_OVERFLOW,
                    "Headers count exceeds maximum " + ReqTraceConfig.MAX_HEADERS_COUNT);
        }

        TraceContext context = TraceHeaderExtractor.extractOrCreate(headers);
        TraceContextHolder.push(context);

        try {
            Map<String, String> responseHeaders = TraceHeaderExtractor.toHeaders(context);
            return new ReqTraceResult(
                    context.traceId(),
                    context.spanId(),
                    context.parentSpanId(),
                    context.nestingDepth(),
                    responseHeaders,
                    TraceContext.shortTraceId(context.traceId())
            );
        } finally {
            TraceContextHolder.pop();
        }
    }

    public ReqTraceResult nestedHandoffTest() {
        TraceContext current = TraceContextHolder.current();
        if (current == null) {
            TraceContext context = TraceContext.builder()
                    .traceId(TraceContext.generateTraceId())
                    .spanId(TraceContext.generateSpanId())
                    .nestingDepth(0)
                    .build();
            TraceContextHolder.push(context);
        }

        try (ExecutorService executor = Executors.newFixedThreadPool(1)) {
            Future<ReqTraceResult> future = executor.submit(TraceHandoff.wrap(() -> {
                TraceContext inner = TraceContextHolder.current();
                if (inner.nestingDepth() > 1) {
                    throw new ReqTraceException(ReqTraceConfig.ERROR_CONTEXT_LEAK, "Nesting overflow detected");
                }
                Map<String, String> headers = TraceHeaderExtractor.toHeaders(inner);
                return new ReqTraceResult(
                        inner.traceId(),
                        inner.spanId(),
                        inner.parentSpanId(),
                        inner.nestingDepth(),
                        headers,
                        TraceContext.shortTraceId(inner.traceId())
                );
            }));
            return future.get(5, TimeUnit.SECONDS);
        } catch (ReqTraceException e) {
            throw e;
        } catch (Exception e) {
            throw new ReqTraceException(ReqTraceConfig.ERROR_CONTEXT_LEAK, "Handoff failed: " + e.getMessage());
        } finally {
            if (current == null) {
                TraceContextHolder.pop();
            }
        }
    }

    public void clearContext() {
        TraceContextHolder.clear();
    }

    public TraceContext getCurrentContext() {
        return TraceContextHolder.current();
    }
}
