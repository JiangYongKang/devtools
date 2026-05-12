package com.devtools.idemkey;

import java.util.List;

public record IdemKeyRequest(
        List<String> keyMaterials,
        IdemKeyAlgorithm algorithm,
        long windowSeconds,
        Integer maxEntries
) {

    public IdemKeyAlgorithm getAlgorithmOrDefault() {
        return algorithm != null ? algorithm : IdemKeyAlgorithm.SHA256_HEX;
    }

    public long getWindowSecondsOrDefault() {
        return windowSeconds > 0 ? windowSeconds : 60;
    }

    public int getMaxEntriesOrDefault() {
        return maxEntries != null ? maxEntries : 10000;
    }
}
