package com.devtools.regex;

public record CaptureGroupInfo(
    int index,
    String name,
    int start,
    int end,
    String value
) {
}
