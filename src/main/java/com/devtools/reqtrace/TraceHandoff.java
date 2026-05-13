package com.devtools.reqtrace;

import java.util.concurrent.Callable;
import java.util.function.Supplier;

public final class TraceHandoff {

    private TraceHandoff() {}

    /**
     * 包装 Runnable：跨线程池边界 handoff 上下文，子线程继承 traceId 并派生新 spanId。
     *
     * <p>线程可见性：捕获调用时当前线程上下文快照，子线程独立栈。
     *
     * <p>子线程继承策略：子线程获得父 traceId，重新生成 spanId，parentSpanId 指向父 spanId。
     *
     * <p>清空时机：任务执行完毕 finally 中自动 pop，避免线程池复用导致泄漏。
     *
     * @param task 待包装任务
     * @return 包装后的 Runnable
     */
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

    /**
     * 包装 Callable：跨线程池边界 handoff 上下文，返回有值任务。
     *
     * <p>线程可见性：同 wrap(Runnable)。
     *
     * <p>子线程继承策略：同 wrap(Runnable)。
     *
     * @param task 待包装任务
     * @param <T> 返回类型
     * @return 包装后的 Callable
     */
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

    /**
     * 包装 Supplier：跨线程池边界 handoff 上下文，函数式风格。
     *
     * <p>线程可见性：同 wrap(Runnable)。
     *
     * <p>子线程继承策略：同 wrap(Runnable)。
     *
     * @param supplier 待包装提供者
     * @param <T> 返回类型
     * @return 包装后的 Supplier
     */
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

    /**
     * 从父上下文创建子上下文：继承 traceId，派生新 spanId，nestingDepth+1。
     */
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
