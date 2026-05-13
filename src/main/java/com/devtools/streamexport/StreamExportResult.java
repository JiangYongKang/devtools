package com.devtools.streamexport;

public record StreamExportResult(
        String status,
        Long totalRows,
        Long writtenRows,
        Long writtenBytes,
        Boolean hadReplacement,
        String errorCode,
        String errorMessage
) {
}
