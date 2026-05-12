package com.devtools.csvturn;

public record CsvTurnResult(
        String outputText,
        Long inputByteSize,
        Long outputByteSize,
        Long rowCount,
        Long columnCount,
        boolean transposed,
        boolean headerRowPresent,
        InputFormat inputFormat,
        OutputFormat outputFormat
) {
}
