package com.devtools.yamljson;

public record ConvertApiSuccessResponse(
        boolean success,
        String output,
        long processedBytes,
        int nestingDepth,
        String version
) {
    public static ConvertApiSuccessResponse create(String output, long processedBytes, int nestingDepth) {
        return new ConvertApiSuccessResponse(true, output, processedBytes, nestingDepth, "1.0.0");
    }
}
