package com.devtools.smsratelimit.api;

import com.devtools.smsratelimit.SmsRateLimitPolicy;

public record SmsRateLimitPolicyApiResponse(
    boolean success,
    SmsRateLimitPolicyData data,
    String errorCode,
    String errorMessage
) {
    public record SmsRateLimitPolicyData(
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
    }

    public static SmsRateLimitPolicyApiResponse fromPolicy(SmsRateLimitPolicy policy) {
        SmsRateLimitPolicyData data = new SmsRateLimitPolicyData(
            policy.ruleVersion(),
            policy.phoneWindowSeconds(),
            policy.phoneLimitPerWindow(),
            policy.phoneBurstLimit(),
            policy.deviceWindowSeconds(),
            policy.deviceLimitPerWindow(),
            policy.deviceBurstLimit(),
            policy.tenantSceneWindowSeconds(),
            policy.tenantSceneLimitPerWindow(),
            policy.tenantSceneBurstLimit(),
            policy.tenantGlobalQps(),
            policy.maxClockSkewMillis(),
            policy.shadowMode(),
            policy.ruleHotUpdateLatencyMaxMillis()
        );
        return new SmsRateLimitPolicyApiResponse(true, data, null, null);
    }
}
