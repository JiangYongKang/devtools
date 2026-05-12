package com.devtools.envkv;

import java.util.List;

public record EnvKvDuplicateInfo(
        String key,
        int firstLineNumber,
        List<Integer> duplicateLineNumbers,
        int totalOccurrences
) {
}
