package com.devtools.smsratelimit;

public class SmsRateLimitException extends RuntimeException {

    private final String errorCode;
    private final String reasonCode;
    private final String windowSnapshotHash;
    private final Long coolDownRemainingSeconds;
    private final String errorDetail;

    public SmsRateLimitException(String errorCode, String message) {
        this(errorCode, message, null, null, null, null);
    }

    public SmsRateLimitException(String errorCode, String message, String reasonCode, 
                                  String windowSnapshotHash, Long coolDownRemainingSeconds, 
                                  String errorDetail) {
        super(message);
        this.errorCode = errorCode;
        this.reasonCode = reasonCode;
        this.windowSnapshotHash = windowSnapshotHash;
        this.coolDownRemainingSeconds = coolDownRemainingSeconds;
        this.errorDetail = errorDetail;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getReasonCode() {
        return reasonCode;
    }

    public String getWindowSnapshotHash() {
        return windowSnapshotHash;
    }

    public Long getCoolDownRemainingSeconds() {
        return coolDownRemainingSeconds;
    }

    public String getErrorDetail() {
        return errorDetail;
    }
}
