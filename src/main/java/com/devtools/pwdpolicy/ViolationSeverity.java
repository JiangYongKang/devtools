package com.devtools.pwdpolicy;

public enum ViolationSeverity {

    CRITICAL(100),
    HIGH(50),
    MEDIUM(30),
    LOW(10);

    private final int priority;

    ViolationSeverity(int priority) {
        this.priority = priority;
    }

    public int getPriority() {
        return priority;
    }
}
