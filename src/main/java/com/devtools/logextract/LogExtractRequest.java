package com.devtools.logextract;

public record LogExtractRequest(
        String logLine,
        LogFormat format,
        String timezone
) {

    public LogFormat formatOrDefault() {
        return format != null ? format : LogFormat.AUTO;
    }

    public String timezoneOrDefault() {
        return timezone != null ? timezone : "UTC";
    }
}
