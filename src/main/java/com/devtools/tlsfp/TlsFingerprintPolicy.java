package com.devtools.tlsfp;

import java.util.Set;

public final class TlsFingerprintPolicy {
    public static final String POLICY_VERSION = "TLFP-v1.0";
    public static final int HASH_TRUNCATE_LENGTH = 16;
    public static final int MAX_SINGLE_ENTRIES = 1;
    public static final int MAX_BATCH_ENTRIES = 100;
    public static final int MAX_EXTENSIONS = 50;
    public static final int MAX_CIPHER_SUITES = 100;
    public static final int FINGERPRINT_LIB_MAX_ENTRIES = 10000;

    public static final Set<String> REQUIRED_FIELDS = Set.of(
        "protocolVersion",
        "cipherSuites",
        "extensionTypes"
    );

    private TlsFingerprintPolicy() {
    }

    public static boolean isFieldRequired(String field) {
        return REQUIRED_FIELDS.contains(field);
    }

    public static boolean isBatchSizeValid(int size) {
        return size >= 1 && size <= MAX_BATCH_ENTRIES;
    }

    public static boolean isPolicyVersionMatch(String version) {
        return POLICY_VERSION.equals(version);
    }
}
