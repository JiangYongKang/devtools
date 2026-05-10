package com.devtools.digest;

public record HashDigestResult(
        String hash,
        HashAlgorithm algorithm,
        HashOutputFormat format,
        byte[] rawBytes,
        String businessKey
) {
}
