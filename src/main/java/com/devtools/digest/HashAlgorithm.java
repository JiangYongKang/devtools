package com.devtools.digest;

public enum HashAlgorithm {

    MD5("MD5"),
    SHA_1("SHA-1"),
    SHA_224("SHA-224"),
    SHA_256("SHA-256"),
    SHA_384("SHA-384"),
    SHA_512("SHA-512");

    private final String jdkAlgorithmName;

    HashAlgorithm(String jdkAlgorithmName) {
        this.jdkAlgorithmName = jdkAlgorithmName;
    }

    public String getJdkAlgorithmName() {
        return jdkAlgorithmName;
    }
}
