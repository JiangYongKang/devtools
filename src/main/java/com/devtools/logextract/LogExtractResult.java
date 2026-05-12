package com.devtools.logextract;

import java.time.Instant;

public record LogExtractResult(
        boolean matched,
        LogFormat detectedFormat,
        LogLevel level,
        Instant timestamp,
        String timestampRaw,
        String message,
        String logger,
        String thread,
        int lineLength,
        String errorCode,
        String errorMessage
) {

    public static LogExtractResult success(
            LogFormat format,
            LogLevel level,
            Instant timestamp,
            String timestampRaw,
            String message,
            String logger,
            String thread,
            int lineLength
    ) {
        return new LogExtractResult(
                true,
                format,
                level,
                timestamp,
                timestampRaw,
                message,
                logger,
                thread,
                lineLength,
                null,
                null
        );
    }

    public static LogExtractResult noMatch(int lineLength) {
        return new LogExtractResult(
                false,
                null,
                LogLevel.UNKNOWN,
                null,
                null,
                null,
                null,
                null,
                lineLength,
                "NO_MATCH",
                "Log line does not match any supported format"
        );
    }

    public static LogExtractResult parseError(String errorCode, String errorMessage, int lineLength) {
        return new LogExtractResult(
                false,
                null,
                LogLevel.UNKNOWN,
                null,
                null,
                null,
                null,
                null,
                lineLength,
                errorCode,
                errorMessage
        );
    }
}
