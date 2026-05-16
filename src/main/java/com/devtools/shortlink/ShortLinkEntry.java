package com.devtools.shortlink;

import java.time.Instant;

public record ShortLinkEntry(
        String slug,
        String targetUrl,
        String tenantId,
        Instant createdAt,
        Instant expireAt,
        String fingerprint,
        boolean oneTimeToken,
        boolean consumed
) {

    public ShortLinkEntry withConsumed(boolean consumed) {
        return new ShortLinkEntry(
                slug, targetUrl, tenantId, createdAt, expireAt,
                fingerprint, oneTimeToken, consumed
        );
    }
}
