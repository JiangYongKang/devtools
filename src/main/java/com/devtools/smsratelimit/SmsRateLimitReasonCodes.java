package com.devtools.smsratelimit;

public class SmsRateLimitReasonCodes {

    public static final String ALLOWED = "ALLOWED";
    public static final String PHONE_LIMIT_EXCEEDED = "PHONE_LIMIT_EXCEEDED";
    public static final String PHONE_BURST_EXCEEDED = "PHONE_BURST_EXCEEDED";
    public static final String DEVICE_LIMIT_EXCEEDED = "DEVICE_LIMIT_EXCEEDED";
    public static final String DEVICE_BURST_EXCEEDED = "DEVICE_BURST_EXCEEDED";
    public static final String TENANT_SCENE_LIMIT_EXCEEDED = "TENANT_SCENE_LIMIT_EXCEEDED";
    public static final String TENANT_SCENE_BURST_EXCEEDED = "TENANT_SCENE_BURST_EXCEEDED";
    public static final String TENANT_GLOBAL_QPS_EXCEEDED = "TENANT_GLOBAL_QPS_EXCEEDED";
    public static final String INVALID_PHONE_SEGMENT = "INVALID_PHONE_SEGMENT";
    public static final String SUPPLIER_RETRYABLE = "SUPPLIER_RETRYABLE";
    public static final String SUPPLIER_NON_RETRYABLE = "SUPPLIER_NON_RETRYABLE";
    public static final String MULTI_DIMENSION_HIT = "MULTI_DIMENSION_HIT";
    public static final String SHADOW_MODE_PASSTHROUGH = "SHADOW_MODE_PASSTHROUGH";
    public static final String CLOCK_SKEW_DETECTED = "CLOCK_SKEW_DETECTED";
}
