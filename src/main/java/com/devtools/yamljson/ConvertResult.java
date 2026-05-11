package com.devtools.yamljson;

public record ConvertResult(
        String output,
        long processedBytes,
        int nestingDepth
) {
}
