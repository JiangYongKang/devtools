package com.devtools.webhookrecv;

import java.util.List;

public record ListEndpointsResponse(
    int total,
    List<EndpointSummary> endpoints
) {
    public record EndpointSummary(
        String endpointId,
        String callbackUrl,
        long ttlMinutes,
        int maxRecords,
        long createdAt,
        long remainingTtlMillis
    ) {
        public static EndpointSummary from(WebhookEndpoint endpoint, String baseUrl) {
            String callbackUrl = baseUrl.endsWith("/")
                    ? baseUrl + "api/webhook/recv/" + endpoint.endpointId()
                    : baseUrl + "/api/webhook/recv/" + endpoint.endpointId();
            return new EndpointSummary(
                    endpoint.endpointId(),
                    callbackUrl,
                    endpoint.ttlMillis() / 60 / 1000,
                    endpoint.maxRecords(),
                    endpoint.createdAt(),
                    endpoint.getRemainingTtlMillis()
            );
        }
    }

    public static ListEndpointsResponse from(List<WebhookEndpoint> endpoints, String baseUrl) {
        List<EndpointSummary> summaries = endpoints.stream()
                .map(e -> EndpointSummary.from(e, baseUrl))
                .toList();
        return new ListEndpointsResponse(summaries.size(), summaries);
    }
}
