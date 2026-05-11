package com.devtools.textdiff;

public record DiffSegment(
    DiffOperation operation,
    String content,
    int leftStartIndex,
    int leftEndIndex,
    int rightStartIndex,
    int rightEndIndex
) {
}
