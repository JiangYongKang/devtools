package com.devtools.smsratelimit;

public record SmsRateLimitPolicy(
    String ruleVersion,
    long phoneWindowSeconds,
    long phoneLimitPerWindow,
    long phoneBurstLimit,
    long deviceWindowSeconds,
    long deviceLimitPerWindow,
    long deviceBurstLimit,
    long tenantSceneWindowSeconds,
    long tenantSceneLimitPerWindow,
    long tenantSceneBurstLimit,
    long tenantGlobalQps,
    long maxClockSkewMillis,
    boolean shadowMode,
    long ruleHotUpdateLatencyMaxMillis
) {

    public static SmsRateLimitPolicy defaultPolicy() {
        return new SmsRateLimitPolicy(
            "1.0.0",
            60,
            5,
            3,
            60,
            10,
            5,
            60,
            100,
            20,
            1000,
            5000,
            false,
            1000
        );
    }

    public static SmsRateLimitPolicy shadowPolicy() {
        return new SmsRateLimitPolicy(
            "1.0.0",
            60,
            5,
            3,
            60,
            10,
            5,
            60,
            100,
            20,
            1000,
            5000,
            true,
            1000
        );
    }
}
