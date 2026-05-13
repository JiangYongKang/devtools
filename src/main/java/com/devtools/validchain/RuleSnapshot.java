package com.devtools.validchain;

import java.util.Collections;
import java.util.List;

public record RuleSnapshot(
        String snapshotId,
        String version,
        List<RuleDefinition> rules
) {
    public RuleSnapshot {
        if (snapshotId == null || snapshotId.isBlank()) {
            throw new ValidChainException("INVALID_SNAPSHOT", "snapshotId cannot be blank");
        }
        if (rules == null) {
            rules = Collections.emptyList();
        } else {
            rules = Collections.unmodifiableList(List.copyOf(rules));
        }
    }
}
