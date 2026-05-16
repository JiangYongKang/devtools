package com.devtools.logringbuffer;

public enum LogLevel {
    DEBUG(1),
    INFO(2),
    WARN(3),
    ERROR(4),
    FATAL(5);

    private final int severity;

    LogLevel(int severity) {
        this.severity = severity;
    }

    public int severity() {
        return severity;
    }

    public static LogLevel fromSeverity(int severity) {
        for (LogLevel level : values()) {
            if (level.severity == severity) {
                return level;
            }
        }
        throw new IllegalArgumentException("Unknown severity: " + severity);
    }
}
