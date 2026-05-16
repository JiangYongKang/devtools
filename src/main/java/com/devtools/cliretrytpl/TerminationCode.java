package com.devtools.cliretrytpl;

public enum TerminationCode {
    SUCCESS,
    MAX_ATTEMPTS_EXHAUSTED,
    NON_RETRYABLE_ERROR,
    BUDGET_EXHAUSTED,
    CIRCUIT_OPEN
}
