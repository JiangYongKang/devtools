package com.devtools.cliretrytpl;

public record RetryAttemptResult(
        int attemptNumber,
        boolean success,
        Long delayMs,
        Long elapsedMs,
        String errorCode,
        ErrorClassification errorClassification
) {
}
