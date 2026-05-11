package com.devtools.webhookrecv;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

public record WebhookEndpoint(
    String endpointId,
    String secretKey,
    boolean verifySignature,
    long ttlMillis,
    int maxRecords,
    long createdAt,
    AtomicLong accessSeq
) {
    public boolean isExpired() {
        return Instant.now().toEpochMilli() > createdAt + ttlMillis;
    }

    public long getRemainingTtlMillis() {
        return Math.max(0, createdAt + ttlMillis - Instant.now().toEpochMilli());
    }

    public long nextAccessSeq() {
        return accessSeq.incrementAndGet();
    }
}
