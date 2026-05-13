package com.devtools.reqtrace;

import java.util.concurrent.Callable;
import java.util.function.Supplier;

public final class TraceHandoff {

    private TraceHandoff() {}

    public static Runnable wrap(Runnable task) {
        TraceContext parentContext = TraceContextHolder.current();
        return () -> {
            TraceContext restored = null;
            try {
                if (parentContext != null) {
                    TraceContext newContext = createChildContext(parentContext);
                    restored = TraceContextHolder.push(newContext);
                }
                task.run();
            } finally {
                if (restored != null) {
                    TraceContextHolder.pop();
                }
            }
        };
    }

    public static <T> Callable<T> wrap(Callable<T> task) {
        TraceContext parentContext = TraceContextHolder.current();
        return () -> {
            TraceContext restored = null;
            try {
                if (parentContext != null) {
                    TraceContext newContext = createChildContext(parentContext);
                    restored = TraceContextHolder.push(newContext);
                }
                return task.call();
            } finally {
                if (restored != null) {
                    TraceContextHolder.pop();
                }
            }
        };
    }

    public static <T> Supplier<T> wrap(Supplier<T> supplier) {
        TraceContext parentContext = TraceContextHolder.current();
        return () -> {
            TraceContext restored = null;
            try {
                if (parentContext != null) {
                    TraceContext newContext = createChildContext(parentContext);
                    restored = TraceContextHolder.push(newContext);
                }
                return supplier.get();
            } finally {
                if (restored != null) {
                    TraceContextHolder.pop();
                }
            }
        };
    }

    private static TraceContext createChildContext(TraceContext parent) {
        return TraceContext.builder()
                .traceId(parent.traceId())
                .spanId(TraceContext.generateSpanId())
                .parentSpanId(parent.spanId())
                .nestingDepth(parent.nestingDepth() + 1)
                .attributes(parent.attributes())
                .build();
    }
}
