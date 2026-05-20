package com.devtools.asyncapi;

public class Issue {
    private final SeverityLevel severity;
    private final String code;
    private final String message;
    private final String location;
    private final String suggestion;

    public Issue(SeverityLevel severity, String code, String message, String location, String suggestion) {
        this.severity = severity;
        this.code = code;
        this.message = message;
        this.location = location;
        this.suggestion = suggestion;
    }

    public SeverityLevel getSeverity() {
        return severity;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public String getLocation() {
        return location;
    }

    public String getSuggestion() {
        return suggestion;
    }
}
