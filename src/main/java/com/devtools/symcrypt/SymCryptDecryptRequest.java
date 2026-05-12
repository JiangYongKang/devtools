package com.devtools.symcrypt;

public record SymCryptDecryptRequest(
        String ciphertext,
        String keyHex,
        String ivHex,
        SymCryptAlgorithm algorithm,
        SymCryptMode mode,
        SymCryptPadding padding,
        SymCryptEncoding encoding
) {
    public static SymCryptDecryptRequest withDefaults(String ciphertext, String keyHex, String ivHex) {
        return new SymCryptDecryptRequest(
                ciphertext, keyHex, ivHex,
                SymCryptAlgorithm.AES,
                SymCryptMode.CBC,
                SymCryptPadding.PKCS5,
                SymCryptEncoding.Base64
        );
    }
}
