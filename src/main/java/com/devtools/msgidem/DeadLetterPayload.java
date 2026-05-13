package com.devtools.msgidem;

import java.time.Instant;
import java.util.Map;

public record DeadLetterPayload(
        String compositeKey,
        String businessKey,
        String deliveryId,
        DeadLetterReason reason,
        String originalMessage,
        Map<String, String> metadata,
        int retryCount,
        Instant firstSeenAt,
        Instant deadLetteredAt,
        String lastErrorMessage
) {
}
