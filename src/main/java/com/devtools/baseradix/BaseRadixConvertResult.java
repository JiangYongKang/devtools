package com.devtools.baseradix;

public record BaseRadixConvertResult(
        String originalValue,
        int sourceRadix,
        int targetRadix,
        String convertedValue,
        boolean isNegative,
        long numericValue
) {
}
