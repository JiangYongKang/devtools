package com.devtools.cliretrytpl;

import java.util.List;

public record RetryTemplateResult(
        String templateName,
        TerminationCode terminationCode,
        int totalAttempts,
        Long totalElapsedMs,
        Long remainingBudgetMs,
        List<RetryAttemptResult> attempts,
        IdempotencyStrategy idempotencyStrategy,
        boolean circuitBreakerTriggered
) {
}
