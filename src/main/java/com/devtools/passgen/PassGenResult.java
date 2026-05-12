package com.devtools.passgen;

import java.util.List;

public record PassGenResult(
        List<String> passwords,
        int count,
        int length,
        String strength,
        double entropyBits
) {
}
