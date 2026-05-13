package com.devtools.reqtrace;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public class TraceContext {

    private static final Pattern VALID_PATTERN = Pattern.compile(ReqTraceConfig.VALID_CHARSET);

    private final String traceId;
    private final String spanId;
    private final String parentSpanId;
    private final int nestingDepth;
    private final Map<String, String> attributes;

    private TraceContext(Builder builder) {
        this.traceId = builder.traceId;
        this.spanId = builder.spanId;
        this.parentSpanId = builder.parentSpanId;
        this.nestingDepth = builder.nestingDepth;
        this.attributes = builder.attributes == null ? new HashMap<>() : new HashMap<>(builder.attributes);
    }

    public String traceId() {
        return traceId;
    }

    public String spanId() {
        return spanId;
    }

    public String parentSpanId() {
        return parentSpanId;
    }

    public int nestingDepth() {
        return nestingDepth;
    }

    public Map<String, String> attributes() {
        return new HashMap<>(attributes);
    }

    /**
     * 生成新的 traceId：UUID v4 去除连字符，32 字符。
     *
     * <p>线程可见性：纯函数，线程安全。
     *
     * <p>子线程继承策略：不适用，生成独立值。
     *
     * <p>最坏情况上界：O(1)。
     *
     * @return 32 字符 traceId
     */
    public static String generateTraceId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 生成新的 spanId：UUID v4 去连字符后取前 16 字符。
     *
     * <p>线程可见性：纯函数，线程安全。
     *
     * <p>子线程继承策略：不适用。
     *
     * <p>最坏情况上界：O(1)。
     *
     * @return 16 字符 spanId
     */
    public static String generateSpanId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    /**
     * 截取 traceId 前 SHORT_ID_LENGTH=8 字符作为短标识，用于日志摘要。
     *
     * <p>风险段：短标识仅用于日志摘要，不保证全局唯一；不应作为跨层对账键（见 DOC_061.md 风险段）。
     *
     * <p>线程可见性：纯函数，线程安全。
     *
     * <p>子线程继承策略：不适用。
     *
     * @param traceId 完整 traceId
     * @return 8 字符短标识，输入过短则原样返回
     */
    public static String shortTraceId(String traceId) {
        if (traceId == null || traceId.length() < ReqTraceConfig.SHORT_ID_LENGTH) {
            return traceId;
        }
        return traceId.substring(0, ReqTraceConfig.SHORT_ID_LENGTH);
    }

    /**
     * 校验 traceId 字符集与长度。
     *
     * <p>线程可见性：纯函数，线程安全。
     *
     * <p>最坏情况上界：正则匹配 O(n)，n <= 64。
     *
     * @param id 待校验 traceId
     * @return 合法返回 true
     */
    public static boolean isValidTraceId(String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        if (id.length() > ReqTraceConfig.MAX_TRACE_ID_LENGTH) {
            return false;
        }
        return VALID_PATTERN.matcher(id).matches();
    }

    /**
     * 校验 spanId 字符集与长度。
     *
     * <p>线程可见性：纯函数，线程安全。
     *
     * <p>最坏情况上界：正则匹配 O(n)，n <= 32。
     *
     * @param id 待校验 spanId
     * @return 合法返回 true
     */
    public static boolean isValidSpanId(String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        if (id.length() > ReqTraceConfig.MAX_SPAN_ID_LENGTH) {
            return false;
        }
        return VALID_PATTERN.matcher(id).matches();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String traceId;
        private String spanId;
        private String parentSpanId;
        private int nestingDepth = 0;
        private Map<String, String> attributes;

        public Builder traceId(String traceId) {
            this.traceId = traceId;
            return this;
        }

        public Builder spanId(String spanId) {
            this.spanId = spanId;
            return this;
        }

        public Builder parentSpanId(String parentSpanId) {
            this.parentSpanId = parentSpanId;
            return this;
        }

        public Builder nestingDepth(int nestingDepth) {
            this.nestingDepth = nestingDepth;
            return this;
        }

        public Builder attribute(String key, String value) {
            if (this.attributes == null) {
                this.attributes = new HashMap<>();
            }
            this.attributes.put(key, value);
            return this;
        }

        public Builder attributes(Map<String, String> attributes) {
            this.attributes = attributes;
            return this;
        }

        public TraceContext build() {
            return new TraceContext(this);
        }
    }
}
