package com.devtools.tiercache;

public record TierCacheApiPutRequest(
        String namespace,
        String key,
        String value
) {

    public TierCachePutRequest toServiceRequest() {
        return new TierCachePutRequest(namespace, key, value);
    }
}
