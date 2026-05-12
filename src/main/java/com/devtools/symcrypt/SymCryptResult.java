package com.devtools.symcrypt;

public record SymCryptResult(
        String output,
        SymCryptAlgorithm algorithm,
        SymCryptMode mode,
        SymCryptPadding padding,
        SymCryptEncoding encoding,
        int inputLength,
        int outputLength
) {
}
