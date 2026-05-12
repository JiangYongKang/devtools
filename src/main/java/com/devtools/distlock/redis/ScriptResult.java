package com.devtools.distlock.redis;

public record ScriptResult(
        boolean isSuccess,
        Long value,
        String message
) {

    public static ScriptResult success(long value) {
        return new ScriptResult(true, value, null);
    }

    public static ScriptResult success() {
        return new ScriptResult(true, null, null);
    }

    public static ScriptResult failure(String message) {
        return new ScriptResult(false, null, message);
    }
}
