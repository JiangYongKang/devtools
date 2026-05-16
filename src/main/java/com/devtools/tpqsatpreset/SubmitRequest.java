package com.devtools.tpqsatpreset;

public record SubmitRequest(
        String presetName,
        Long timeoutMs
) {}
