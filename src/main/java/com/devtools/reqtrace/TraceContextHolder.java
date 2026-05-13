package com.devtools.reqtrace;

import java.util.ArrayDeque;
import java.util.Deque;

public final class TraceContextHolder {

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

    public static TraceContext current() {
        Deque<TraceContext> stack = HOLDER.get();
        return stack.isEmpty() ? null : stack.peekLast();
    }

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

    public static TraceContext pop() {
        Deque<TraceContext> stack = HOLDER.get();
        if (stack.isEmpty()) {
            return null;
        }
        return stack.removeLast();
    }

    public static void clear() {
        HOLDER.get().clear();
    }

    public static int depth() {
        return HOLDER.get().size();
    }
}
