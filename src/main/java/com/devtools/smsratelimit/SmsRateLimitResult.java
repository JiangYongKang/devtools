package com.devtools.smsratelimit;

import java.util.List;

public record SmsRateLimitResult(
    boolean allowed,
    String reasonCode,
    String windowSnapshotHash,
    Long coolDownRemainingSeconds,
    String ruleVersion,
    List<String> hitDimensions,
    boolean shadowMode,
    String auditTraceId
) {
}
