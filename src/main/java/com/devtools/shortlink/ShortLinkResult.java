package com.devtools.shortlink;

import java.time.Instant;

public record ShortLinkResult(
        String slug,
        String targetUrl,
        String tenantId,
        Instant createdAt,
        Instant expireAt,
        String fingerprint,
        Boolean oneTimeToken,
        Integer collisionRetries,
        String policyVersion,
        String alphabetVersion
) {
}
