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

    public static String generateTraceId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    public static String generateSpanId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    public static String shortTraceId(String traceId) {
        if (traceId == null || traceId.length() < ReqTraceConfig.SHORT_ID_LENGTH) {
            return traceId;
        }
        return traceId.substring(0, ReqTraceConfig.SHORT_ID_LENGTH);
    }

    public static boolean isValidTraceId(String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        if (id.length() > ReqTraceConfig.MAX_TRACE_ID_LENGTH) {
            return false;
        }
        return VALID_PATTERN.matcher(id).matches();
    }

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
