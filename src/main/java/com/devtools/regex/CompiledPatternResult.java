package com.devtools.regex;

import java.util.regex.Pattern;

public record CompiledPatternResult(
    Pattern compiledPattern,
    String pattern,
    int flags,
    int captureGroupCount
) {
}
