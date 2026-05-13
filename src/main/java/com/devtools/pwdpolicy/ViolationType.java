package com.devtools.pwdpolicy;

public enum ViolationType {

    LENGTH_TOO_SHORT("length_too_short", ViolationSeverity.CRITICAL),
    LENGTH_TOO_LONG("length_too_long", ViolationSeverity.CRITICAL),
    BYTES_TOO_LARGE("bytes_too_large", ViolationSeverity.CRITICAL),
    MISSING_REQUIRED_CHAR_CLASS("missing_required_char_class", ViolationSeverity.HIGH),
    TOO_MANY_SAME_CLASS("too_many_same_class", ViolationSeverity.MEDIUM),
    ENTROPY_BELOW_MIN("entropy_below_min", ViolationSeverity.CRITICAL),
    WEAK_PASSWORD_MATCH("weak_password_match", ViolationSeverity.CRITICAL),
    HISTORY_REPEAT("history_repeat", ViolationSeverity.CRITICAL),
    ILLEGAL_UNICODE("illegal_unicode", ViolationSeverity.CRITICAL);

    private final String code;
    private final ViolationSeverity severity;

    ViolationType(String code, ViolationSeverity severity) {
        this.code = code;
        this.severity = severity;
    }

    public String getCode() {
        return code;
    }

    public ViolationSeverity getSeverity() {
        return severity;
    }
}
