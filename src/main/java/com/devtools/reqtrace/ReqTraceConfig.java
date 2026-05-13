package com.devtools.reqtrace;

public final class ReqTraceConfig {

    private ReqTraceConfig() {}

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String SPAN_ID_HEADER = "X-Span-Id";
    public static final String PARENT_SPAN_ID_HEADER = "X-Parent-Span-Id";
    public static final String OTEL_TRACEPARENT_HEADER = "traceparent";
    public static final String OTEL_TRACESTATE_HEADER = "tracestate";

    public static final int MAX_TRACE_ID_LENGTH = 64;
    public static final int MAX_SPAN_ID_LENGTH = 32;
    public static final int MAX_HEADERS_COUNT = 16;
    public static final int MAX_NESTING_DEPTH = 32;

    public static final String VALID_CHARSET = "^[a-zA-Z0-9\\-_.]+$";
    public static final int SHORT_ID_LENGTH = 8;

    public static final String ERROR_NULL_REQUEST = "NULL_REQUEST";
    public static final String ERROR_ILLEGAL_LENGTH = "ILLEGAL_LENGTH";
    public static final String ERROR_ILLEGAL_CHARSET = "ILLEGAL_CHARSET";
    public static final String ERROR_NESTING_OVERFLOW = "NESTING_OVERFLOW";
    public static final String ERROR_HEADERS_OVERFLOW = "HEADERS_OVERFLOW";
    public static final String ERROR_CONTEXT_LEAK = "CONTEXT_LEAK";
}
