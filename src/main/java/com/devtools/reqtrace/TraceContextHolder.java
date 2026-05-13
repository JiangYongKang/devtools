package com.devtools.reqtrace;

import java.util.ArrayDeque;
import java.util.Deque;

public final class TraceContextHolder {

    /**
     * 线程本地上下文栈：使用 InheritableThreadLocal 实现子线程自动继承栈顶上下文。
     *
     * <p>线程可见性：ThreadLocal 保证线程间隔离，子线程创建时复制父线程栈顶元素。
     *
     * <p>子线程继承策略：子线程获得父线程栈顶上下文的浅拷贝（独立栈），栈底元素指向父栈顶。
     *
     * <p>最坏情况上下文栈深度：单线程栈最大 32 层，超过 MAX_NESTING_DEPTH 时抛出 NESTING_OVERFLOW。
     */
    private static final InheritableThreadLocal<Deque<TraceContext>> HOLDER = new InheritableThreadLocal<>() {
        @Override
        protected Deque<TraceContext> initialValue() {
            return new ArrayDeque<>();
        }

        @Override
        @SuppressWarnings("unchecked")
        protected Deque<TraceContext> childValue(Deque<TraceContext> parentValue) {
            if (parentValue == null || parentValue.isEmpty()) {
                return new ArrayDeque<>();
            }
            TraceContext parent = parentValue.peekLast();
            Deque<TraceContext> child = new ArrayDeque<>();
            child.add(parent);
            return child;
        }
    };

    private TraceContextHolder() {}

    /**
     * 获取当前线程栈顶上下文（最内层嵌套）。
     *
     * <p>线程可见性：仅对当前线程可见。
     *
     * <p>子线程继承策略：子线程可获取继承的父线程栈顶上下文。
     *
     * <p>最坏情况上界：O(1)，直接取栈顶。
     *
     * @return 当前上下文，无则 null
     */
    public static TraceContext current() {
        Deque<TraceContext> stack = HOLDER.get();
        return stack.isEmpty() ? null : stack.peekLast();
    }

    /**
     * 入栈新上下文，用于嵌套层级或异步 handoff。
     *
     * <p>线程可见性：仅对当前线程可见。
     *
     * <p>子线程继承策略：入栈后创建的子线程将继承新栈顶。
     *
     * <p>最坏情况上下文栈深度：超过 MAX_NESTING_DEPTH=32 时抛出 NESTING_OVERFLOW。
     *
     * @param context 新上下文
     * @return 入栈后的上下文
     * @throws ReqTraceException 上下文为 null 或栈溢出
     */
    public static TraceContext push(TraceContext context) {
        if (context == null) {
            throw new ReqTraceException(ReqTraceConfig.ERROR_NULL_REQUEST, "Context cannot be null");
        }
        Deque<TraceContext> stack = HOLDER.get();
        if (stack.size() >= ReqTraceConfig.MAX_NESTING_DEPTH) {
            throw new ReqTraceException(ReqTraceConfig.ERROR_NESTING_OVERFLOW,
                    "Nesting depth exceeds maximum " + ReqTraceConfig.MAX_NESTING_DEPTH);
        }
        stack.addLast(context);
        return context;
    }

    /**
     * 出栈当前上下文，恢复外层上下文。
     *
     * <p>线程可见性：仅对当前线程可见。
     *
     * <p>子线程继承策略：出栈后子线程继承将使用新栈顶（若有）。
     *
     * <p>最坏情况上界：O(1)，直接出栈。
     *
     * @return 被弹出的上下文，栈空则 null
     */
    public static TraceContext pop() {
        Deque<TraceContext> stack = HOLDER.get();
        if (stack.isEmpty()) {
            return null;
        }
        return stack.removeLast();
    }

    /**
     * 清空当前线程上下文栈，用于泄漏检测或请求结束。
     *
     * <p>线程可见性：仅对当前线程可见，不影响其他线程。
     *
     * <p>子线程继承策略：清空后新创建子线程将继承空栈。
     *
     * <p>最坏情况上界：O(1)，清空 ArrayDeque。
     */
    public static void clear() {
        HOLDER.get().clear();
    }

    /**
     * 返回当前线程栈深度，用于泄漏检测。
     *
     * <p>线程可见性：仅对当前线程可见。
     *
     * <p>最坏情况上界：O(1)。
     *
     * @return 栈深度
     */
    public static int depth() {
        return HOLDER.get().size();
    }
}
