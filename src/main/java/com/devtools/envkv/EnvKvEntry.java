package com.devtools.envkv;

public record EnvKvEntry(
        String key,
        String value,
        int firstLineNumber,
        int lastLineNumber,
        boolean hasQuotes,
        String quoteType
) {
}
