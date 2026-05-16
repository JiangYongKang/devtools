package com.devtools.smsratelimit;

public record SmsRateLimitRequest(
    String phoneNumber,
    String deviceFingerprint,
    String tenantId,
    String businessScene,
    String supplierResponse,
    boolean isRetryableSupplierError
) {
    public SmsRateLimitRequest {
        if (phoneNumber == null || phoneNumber.isBlank()) {
            throw new SmsRateLimitException("INVALID_PHONE", "Phone number is required");
        }
    }
}
