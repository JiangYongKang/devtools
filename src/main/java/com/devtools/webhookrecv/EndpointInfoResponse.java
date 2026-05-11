package com.devtools.webhookrecv;

import java.util.List;

public record EndpointInfoResponse(
    String endpointId,
    String callbackUrl,
    long ttlMinutes,
    int maxRecords,
    boolean verifySignature,
    long createdAt,
    long remainingTtlMillis,
    int recordCount,
    List<WebhookRecord> records
) {
    public static EndpointInfoResponse from(WebhookEndpoint endpoint,
                                            List<WebhookRecord> records,
                                            String baseUrl) {
        String callbackUrl = baseUrl.endsWith("/")
                ? baseUrl + "api/webhook/recv/" + endpoint.endpointId()
                : baseUrl + "/api/webhook/recv/" + endpoint.endpointId();
        return new EndpointInfoResponse(
                endpoint.endpointId(),
                callbackUrl,
                endpoint.ttlMillis() / 60 / 1000,
                endpoint.maxRecords(),
                endpoint.verifySignature(),
                endpoint.createdAt(),
                endpoint.getRemainingTtlMillis(),
                records.size(),
                records
        );
    }
}
