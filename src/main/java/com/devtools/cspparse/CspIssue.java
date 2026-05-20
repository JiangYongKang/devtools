package com.devtools.cspparse;

public class CspIssue {
    private final SeverityLevel severity;
    private final String code;
    private final String message;
    private final String directive;
    private final String suggestion;

    public CspIssue(SeverityLevel severity, String code, String message, String directive, String suggestion) {
        this.severity = severity;
        this.code = code;
        this.message = message;
        this.directive = directive;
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

    public String getDirective() {
        return directive;
    }

    public String getSuggestion() {
        return suggestion;
    }
}
