package com.devtools.openapifmt;

import java.util.List;

public record ValidationRequest(
        List<String> documents,
        FormatOptions options,
        String version
) {

    public record FormatOptions(
            boolean prettyPrint,
            int indentSize,
            boolean sortKeys,
            boolean preserveComments,
            boolean mergeDocuments,
            String outputFormat
    ) {}
}
