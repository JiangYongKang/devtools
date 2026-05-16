package com.devtools.smsratelimit.api;

public record SmsRateLimitApiRequest(
    String phoneNumber,
    String deviceFingerprint,
    String tenantId,
    String businessScene,
    String supplierResponse,
    Boolean isRetryableSupplierError
) {
    public SmsRateLimitApiRequest {
        if (isRetryableSupplierError == null) {
            isRetryableSupplierError = false;
        }
    }
}
