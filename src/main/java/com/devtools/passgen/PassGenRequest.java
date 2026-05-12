package com.devtools.passgen;

import java.util.List;

public record PassGenRequest(
        Integer length,
        Integer minLength,
        Integer maxLength,
        Boolean includeUpperCase,
        Boolean includeLowerCase,
        Boolean includeNumbers,
        Boolean includeSymbols,
        Boolean excludeAmbiguous,
        List<String> forbiddenSubstrings,
        Integer count,
        Long seed
) {
    public static PassGenRequest withDefaults(Integer length) {
        return new PassGenRequest(
                length, null, null,
                true, true, true, true,
                false, null,
                1, null
        );
    }

    public static PassGenRequest withAllDefaults() {
        return new PassGenRequest(
                16, null, null,
                true, true, true, true,
                false, null,
                1, null
        );
    }
}
