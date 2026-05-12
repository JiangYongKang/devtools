package com.devtools.featflag;

public record EvalItem(
        String flagKey,
        String hashKey,
        String namespace,
        String localVersion,
        String remoteVersion
) {
    public EvalItem {
        if (flagKey == null) {
            throw new FeatFlagException("INVALID_REQUEST", "flagKey cannot be null");
        }
        if (hashKey == null) {
            throw new FeatFlagException("INVALID_REQUEST", "hashKey cannot be null");
        }
    }
}
