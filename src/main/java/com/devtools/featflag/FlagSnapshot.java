package com.devtools.featflag;

import java.util.Map;

public record FlagSnapshot(
        String namespace,
        String version,
        Map<String, FlagConfig> flags
) {
    public FlagSnapshot {
        if (flags == null) {
            throw new FeatFlagException("INVALID_SNAPSHOT", "flags cannot be null");
        }
    }
}
