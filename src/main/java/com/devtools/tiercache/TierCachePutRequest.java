package com.devtools.tiercache;

public record TierCachePutRequest(
        String namespace,
        String key,
        String value
) {}
