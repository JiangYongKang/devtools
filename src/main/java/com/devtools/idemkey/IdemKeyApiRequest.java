package com.devtools.idemkey;

import java.util.List;

public record IdemKeyApiRequest(
        List<String> keyMaterials,
        String idemKey,
        String algorithm,
        Long windowSeconds,
        Integer maxEntries
) {

    public IdemKeyRequest toServiceRequest() {
        IdemKeyAlgorithm algo = null;
        if (algorithm != null) {
            try {
                algo = IdemKeyAlgorithm.valueOf(algorithm.toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new IdemKeyException("INVALID_ALGORITHM", "Unknown algorithm: " + algorithm);
            }
        }
        return new IdemKeyRequest(
                keyMaterials,
                algo,
                windowSeconds != null ? windowSeconds : 0,
                maxEntries
        );
    }
}
