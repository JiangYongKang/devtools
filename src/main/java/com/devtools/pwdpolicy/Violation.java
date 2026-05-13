package com.devtools.pwdpolicy;

import java.util.Map;

public record Violation(
        ViolationType type,
        String messageKey,
        Map<String, Object> context,
        int order
) implements Comparable<Violation> {

    @Override
    public int compareTo(Violation other) {
        int severityCompare = Integer.compare(other.type.getSeverity().getPriority(), this.type.getSeverity().getPriority());
        if (severityCompare != 0) return severityCompare;
        return Integer.compare(this.order, other.order);
    }

    public static Violation of(ViolationType type, String messageKey, int order) {
        return new Violation(type, messageKey, Map.of(), order);
    }

    public static Violation of(ViolationType type, String messageKey, Map<String, Object> context, int order) {
        return new Violation(type, messageKey, context, order);
    }
}
