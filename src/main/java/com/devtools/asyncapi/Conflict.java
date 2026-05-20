package com.devtools.asyncapi;

public class Conflict {
    private final String conflictType;
    private final SeverityLevel severity;
    private final String channel;
    private final String message;
    private final String detail;

    public Conflict(String conflictType, SeverityLevel severity, String channel, String message, String detail) {
        this.conflictType = conflictType;
        this.severity = severity;
        this.channel = channel;
        this.message = message;
        this.detail = detail;
    }

    public String getConflictType() {
        return conflictType;
    }

    public SeverityLevel getSeverity() {
        return severity;
    }

    public String getChannel() {
        return channel;
    }

    public String getMessage() {
        return message;
    }

    public String getDetail() {
        return detail;
    }
}
