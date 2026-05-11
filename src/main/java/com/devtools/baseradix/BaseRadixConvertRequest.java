package com.devtools.baseradix;

public record BaseRadixConvertRequest(
        String value,
        int sourceRadix,
        int targetRadix,
        Boolean allowNegative,
        Boolean allowLeadingZeros,
        String separator,
        Integer outputMinLength,
        Boolean outputUpperCase
) {
}
