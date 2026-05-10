package com.devtools.digest;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

public record HashDigestRequest(
        byte[] data,
        String text,
        String charset,
        HashAlgorithm algorithm,
        HashOutputFormat format,
        String businessKey
) {

    public static HashDigestRequest fromBytes(byte[] data, HashAlgorithm algorithm) {
        return new HashDigestRequest(data, null, null, algorithm, null, null);
    }

    public static HashDigestRequest fromBytes(byte[] data, HashAlgorithm algorithm, HashOutputFormat format) {
        return new HashDigestRequest(data, null, null, algorithm, format, null);
    }

    public static HashDigestRequest fromText(String text, HashAlgorithm algorithm) {
        return new HashDigestRequest(null, text, null, algorithm, null, null);
    }

    public static HashDigestRequest fromText(String text, String charset, HashAlgorithm algorithm) {
        return new HashDigestRequest(null, text, charset, algorithm, null, null);
    }

    public static HashDigestRequest fromText(String text, Charset charset, HashAlgorithm algorithm) {
        return new HashDigestRequest(null, text, charset != null ? charset.name() : StandardCharsets.UTF_8.name(), algorithm, null, null);
    }
}
