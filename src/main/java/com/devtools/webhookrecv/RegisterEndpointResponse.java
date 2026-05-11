package com.devtools.webhookrecv;

public record RegisterEndpointResponse(
    String endpointId,
    String callbackUrl,
    long ttlMinutes,
    int maxRecords,
    boolean verifySignature,
    long createdAt,
    long remainingTtlMillis
) {
    public static RegisterEndpointResponse from(WebhookEndpoint endpoint, String baseUrl) {
        String callbackUrl = baseUrl.endsWith("/")
                ? baseUrl + "api/webhook/recv/" + endpoint.endpointId()
                : baseUrl + "/api/webhook/recv/" + endpoint.endpointId();
        return new RegisterEndpointResponse(
                endpoint.endpointId(),
                callbackUrl,
                endpoint.ttlMillis() / 60 / 1000,
                endpoint.maxRecords(),
                endpoint.verifySignature(),
                endpoint.createdAt(),
                endpoint.getRemainingTtlMillis()
        );
    }
}
