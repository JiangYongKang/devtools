package com.devtools.tiercache;

public record TierCacheApiGetRequest(
        String namespace,
        String key
) {

    public TierCacheGetRequest toServiceRequest() {
        return new TierCacheGetRequest(namespace, key);
    }
}
