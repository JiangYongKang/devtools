package com.devtools.cliretrytpl;

public interface RetryLifecycleHook {

    void beforeAttempt(int attemptNumber, RetryTemplateConfig config);

    void afterAttempt(int attemptNumber, RetryAttemptResult result, RetryTemplateConfig config);

    void onTermination(RetryTemplateResult result, RetryTemplateConfig config);

    void onCircuitBreak(RetryTemplateConfig config);
}
