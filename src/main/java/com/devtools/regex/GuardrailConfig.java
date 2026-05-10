package com.devtools.regex;

public record GuardrailConfig(
    long timeoutMs,
    int maxInputLength,
    int maxPatternLength,
    int maxMatches,
    int maxCaptureGroups
) {

    // 护栏与并发假设：使用守护线程池执行匹配，Future.get(timeout)控制超时
    // 索引基准选择：所有偏移使用UTF-16代码单元索引（与java.lang.String一致）

    public static GuardrailConfig defaultConfig() {
        return new GuardrailConfig(500, 1_000_000, 10_000, 10_000, 100);
    }

    public static GuardrailConfig strictConfig() {
        return new GuardrailConfig(100, 10_000, 1_000, 100, 10);
    }

    public static GuardrailConfig lenientConfig() {
        return new GuardrailConfig(5_000, 10_000_000, 100_000, 100_000, 1_000);
    }

    public GuardrailConfig withTimeoutMs(long timeoutMs) {
        return new GuardrailConfig(timeoutMs, maxInputLength, maxPatternLength, maxMatches, maxCaptureGroups);
    }

    public GuardrailConfig withMaxInputLength(int maxInputLength) {
        return new GuardrailConfig(timeoutMs, maxInputLength, maxPatternLength, maxMatches, maxCaptureGroups);
    }

    public GuardrailConfig withMaxPatternLength(int maxPatternLength) {
        return new GuardrailConfig(timeoutMs, maxInputLength, maxPatternLength, maxMatches, maxCaptureGroups);
    }

    public GuardrailConfig withMaxMatches(int maxMatches) {
        return new GuardrailConfig(timeoutMs, maxInputLength, maxPatternLength, maxMatches, maxCaptureGroups);
    }

    public GuardrailConfig withMaxCaptureGroups(int maxCaptureGroups) {
        return new GuardrailConfig(timeoutMs, maxInputLength, maxPatternLength, maxMatches, maxCaptureGroups);
    }
}
