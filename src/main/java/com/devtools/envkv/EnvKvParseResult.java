package com.devtools.envkv;

import java.util.List;

public record EnvKvParseResult(
        List<EnvKvEntry> entries,
        List<EnvKvDuplicateInfo> duplicates,
        List<String> ignoredComments,
        int totalLines,
        int parsedLines,
        int commentLines,
        int emptyLines
) {
}
