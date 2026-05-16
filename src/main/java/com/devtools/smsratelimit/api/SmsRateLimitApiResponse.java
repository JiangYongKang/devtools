package com.devtools.smsratelimit.api;

import java.util.List;

public record SmsRateLimitApiResponse(
    boolean success,
    SmsRateLimitApiData data,
    String errorCode,
    String errorMessage,
    String reasonCode,
    String windowSnapshotHash,
    Long coolDownRemainingSeconds,
    String errorDetail
) {
    public record SmsRateLimitApiData(
        boolean allowed,
        String reasonCode,
        String windowSnapshotHash,
        Long coolDownRemainingSeconds,
        String ruleVersion,
        List<String> hitDimensions,
        boolean shadowMode,
        String auditTraceId
    ) {
    }

    public static SmsRateLimitApiResponse success(SmsRateLimitApiData data) {
        return new SmsRateLimitApiResponse(true, data, null, null, 
                                            data.reasonCode(), data.windowSnapshotHash(), 
                                            data.coolDownRemainingSeconds(), null);
    }

    public static SmsRateLimitApiResponse error(String errorCode, String errorMessage,
                                                 String reasonCode, String windowSnapshotHash,
                                                 Long coolDownRemainingSeconds, String errorDetail) {
        return new SmsRateLimitApiResponse(false, null, errorCode, errorMessage,
                                            reasonCode, windowSnapshotHash, 
                                            coolDownRemainingSeconds, errorDetail);
    }
}
