package com.devtools.webhookrecv;

import java.util.Map;

public record WebhookRecord(
    long sequence,
    long receivedAt,
    String method,
    Map<String, String> headers,
    String rawBody,
    boolean bodyTruncated,
    String bodyParseError
) {}
