package com.devtools.tiercache;

public record TierCacheGetRequest(
        String namespace,
        String key
) {}
