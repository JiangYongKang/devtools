package com.devtools.webhookrecv;

public record WebhookErrorResponse(
    String errorCode,
    String message
) {
    public static WebhookErrorResponse create(String errorCode, String message) {
        return new WebhookErrorResponse(errorCode, message);
    }
}
