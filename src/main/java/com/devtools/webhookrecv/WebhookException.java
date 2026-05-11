package com.devtools.webhookrecv;

public class WebhookException extends RuntimeException {
    private final String errorCode;

    public WebhookException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public WebhookException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
