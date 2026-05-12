package com.devtools.tiercache;

public record TierCacheGetResult(
        boolean hit,
        Integer hitLevel,
        String value
) {}
