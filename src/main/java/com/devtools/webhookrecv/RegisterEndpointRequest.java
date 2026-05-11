package com.devtools.webhookrecv;

public record RegisterEndpointRequest(
    Long ttlMinutes,
    Integer maxRecords,
    String secretKey,
    Boolean verifySignature
) {}
