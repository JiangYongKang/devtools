package com.devtools.logextract;

import java.util.List;

public record LogExtractBatchRequest(
        List<String> logLines,
        LogFormat format,
        String timezone,
        Boolean failFast
) {

    public LogFormat formatOrDefault() {
        return format != null ? format : LogFormat.AUTO;
    }

    public String timezoneOrDefault() {
        return timezone != null ? timezone : "UTC";
    }

    public boolean failFastOrDefault() {
        return failFast != null && failFast;
    }
}
