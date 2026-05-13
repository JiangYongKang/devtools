package com.devtools.schedidem.api;

import com.devtools.schedidem.SchedIdemResult;

import java.time.Instant;
import java.util.List;

public record SchedIdemApiResult(
        String triggerKey,
        String scheduleExpression,
        String expressionVersion,
        String idemSalt,
        String triggerState,
        Instant evaluatedAt,
        Instant targetFireTime,
        Instant windowStart,
        Instant windowEnd,
        boolean shouldFire,
        boolean isMissed,
        boolean hasConflict,
        List<ApiTriggerRecord> history,
        String hintSummary
) {

    public static SchedIdemApiResult from(SchedIdemResult result) {
        List<ApiTriggerRecord> history = result.history() != null
                ? result.history().stream().map(ApiTriggerRecord::from).toList()
                : null;

        return new SchedIdemApiResult(
                result.triggerKey(),
                result.scheduleExpression(),
                result.expressionVersion(),
                result.idemSalt(),
                result.triggerState(),
                result.evaluatedAt(),
                result.targetFireTime(),
                result.windowStart(),
                result.windowEnd(),
                result.shouldFire(),
                result.isMissed(),
                result.hasConflict(),
                history,
                result.hintSummary()
        );
    }

    public record ApiTriggerRecord(
            String instanceId,
            Instant acquiredAt,
            Instant targetFireTime,
            String triggerKey,
            String idemSalt
    ) {
        public static ApiTriggerRecord from(SchedIdemResult.TriggerRecord record) {
            return new ApiTriggerRecord(
                    record.instanceId(),
                    record.acquiredAt(),
                    record.targetFireTime(),
                    record.triggerKey(),
                    record.idemSalt()
            );
        }
    }
}
