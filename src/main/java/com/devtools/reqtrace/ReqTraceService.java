package com.devtools.reqtrace;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class ReqTraceService {

    /**
     * 从请求头提取追踪标识，无效时拒绝，缺失时派生。
     *
     * <p>线程可见性：无成员状态，线程安全；上下文栈为 ThreadLocal。
     *
     * <p>子线程继承策略：本方法在当前线程入栈并立即出栈（try-finally），若需异步继承需调用方使用 TraceHandoff。
     *
     * <p>最坏情况上界：头数量校验 O(1) + 头提取 O(5) 个候选头。
     *
     * <p>拒绝语义：头数量 > 16、长度越界、非法字符集均直接 400 拒绝，不静默降级。
     *
     * @param request 请求体，可 null
     * @return 追踪结果
     * @throws ReqTraceException 拒绝情形
     */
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

    /**
     * 嵌套 handoff 测试：在新线程池中执行任务，验证 traceId 保持、spanId 独立。
     *
     * <p>线程可见性：使用 TraceHandoff.wrap() 捕获当前上下文，跨线程池 handoff。
     *
     * <p>子线程继承策略：子线程继承 traceId，派生新 spanId，nestingDepth+1。
     *
     * <p>最坏情况上界：提交 1 个任务到固定线程池，超时 5 秒。
     *
     * @return 子线程中的追踪结果
     * @throws ReqTraceException handoff 失败或嵌套溢出
     */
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

        ExecutorService executor = Executors.newFixedThreadPool(1);
        try {
            java.util.concurrent.Callable<ReqTraceResult> task = () -> {
                TraceContext inner = TraceContextHolder.current();
                Map<String, String> headers = TraceHeaderExtractor.toHeaders(inner);
                return new ReqTraceResult(
                        inner.traceId(),
                        inner.spanId(),
                        inner.parentSpanId(),
                        inner.nestingDepth(),
                        headers,
                        TraceContext.shortTraceId(inner.traceId())
                );
            };
            Future<ReqTraceResult> future = executor.submit(TraceHandoff.wrap(task));
            return future.get(5, TimeUnit.SECONDS);
        } catch (ReqTraceException e) {
            throw e;
        } catch (Exception e) {
            throw new ReqTraceException(ReqTraceConfig.ERROR_CONTEXT_LEAK, "Handoff failed: " + e.getMessage());
        } finally {
            executor.shutdown();
            if (current == null) {
                TraceContextHolder.pop();
            }
        }
    }

    /**
     * 清空当前线程上下文栈，用于泄漏检测。
     *
     * <p>线程可见性：仅当前线程。
     *
     * <p>子线程继承策略：已创建子线程不受影响，新子线程将继承空栈。
     */
    public void clearContext() {
        TraceContextHolder.clear();
    }

    /**
     * 获取当前线程栈顶上下文，用于测试断言。
     *
     * <p>线程可见性：仅当前线程。
     *
     * @return 当前上下文，无则 null
     */
    public TraceContext getCurrentContext() {
        return TraceContextHolder.current();
    }
}
