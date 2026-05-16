package com.devtools.shortlink;

import java.time.Instant;

public record ShortLinkRequest(
        String tenantId,
        String targetUrl,
        String customSlug,
        Integer minSlugLength,
        String alphabet,
        String idemKey,
        Long ttlSeconds,
        String fingerprintSalt,
        Boolean oneTimeToken
) {

    public int getMinSlugLengthOrDefault() {
        return minSlugLength != null ? minSlugLength : ShortLinkConfig.MIN_SLUG_LENGTH;
    }

    public String getAlphabetOrDefault() {
        return alphabet != null ? alphabet : ShortLinkConfig.ALPHABET_BASE62;
    }

    public long getTtlSecondsOrDefault() {
        return ttlSeconds != null ? ttlSeconds : Long.MAX_VALUE;
    }

    public boolean isOneTimeTokenOrDefault() {
        return oneTimeToken != null ? oneTimeToken : false;
    }
}
