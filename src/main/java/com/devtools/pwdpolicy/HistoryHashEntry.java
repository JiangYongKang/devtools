package com.devtools.pwdpolicy;

public record HistoryHashEntry(
        String hashAlgorithm,
        String hashValue,
        String salt
) {

    public static final String ALG_SHA256 = "SHA-256";
    public static final String ALG_SHA512 = "SHA-512";
    public static final String ALG_PBKDF2 = "PBKDF2";
}
