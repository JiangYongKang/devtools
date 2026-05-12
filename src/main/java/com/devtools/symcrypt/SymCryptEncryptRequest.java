package com.devtools.symcrypt;

public record SymCryptEncryptRequest(
        String plaintext,
        String keyHex,
        String ivHex,
        SymCryptAlgorithm algorithm,
        SymCryptMode mode,
        SymCryptPadding padding,
        SymCryptEncoding encoding
) {
    public static SymCryptEncryptRequest withDefaults(String plaintext, String keyHex, String ivHex) {
        return new SymCryptEncryptRequest(
                plaintext, keyHex, ivHex,
                SymCryptAlgorithm.AES,
                SymCryptMode.CBC,
                SymCryptPadding.PKCS5,
                SymCryptEncoding.Base64
        );
    }
}
