package com.devtools.oauth2cc;

/**
 * issuer 白名单与 scope 字符集配置快照。
 * 线程安全：类加载时构建只读快照，运行时不可变，所有读取路径无锁。
 */
public final class IssuerConfigSnapshot {

    public static final int MAX_ISSUER_LENGTH = 2048;
    public static final int MAX_CLIENT_ID_LENGTH = 256;
    public static final int MAX_CLIENT_SECRET_LENGTH = 4096;
    public static final int MAX_SCOPE_LENGTH = 8192;
    public static final int MAX_SCOPE_COUNT = 64;
    public static final int MAX_ISSUER_SCOPE_COMBINATIONS = 1024;

    public static final int DEFAULT_CACHE_TTL_SECONDS = 3540;
    public static final int DEFAULT_REFRESH_WINDOW_SECONDS = 60;
    public static final int CLOCK_SKEW_SECONDS = 30;

    public static final String SCOPE_CHARSET_PATTERN = "^[a-zA-Z0-9._\\-:]+$";

    private static final java.util.Set<String> DEFAULT_ALLOWED_ISSUERS = java.util.Set.of(
            "https://localhost/oauth2",
            "https://127.0.0.1/oauth2",
            "https://auth.example.com",
            "https://auth.test.local"
    );

    private static final java.util.Set<String> ALLOWED_ISSUERS;

    static {
        java.util.Set<String> issuers = new java.util.HashSet<>(DEFAULT_ALLOWED_ISSUERS);
        String envIssuers = System.getenv("OAUTH2CC_ALLOWED_ISSUERS");
        if (envIssuers != null && !envIssuers.isBlank()) {
            for (String issuer : envIssuers.split(",")) {
                String trimmed = issuer.trim();
                if (!trimmed.isEmpty()) {
                    issuers.add(trimmed);
                }
            }
        }
        ALLOWED_ISSUERS = java.util.Collections.unmodifiableSet(issuers);
    }

    private IssuerConfigSnapshot() {
    }

    /**
     * 检查 issuer 是否在白名单中。
     * 并发去重互斥范围：无，仅读取不可变集合。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public static boolean isIssuerAllowed(String issuer) {
        return issuer != null && ALLOWED_ISSUERS.contains(issuer);
    }

    /**
     * 获取允许的 issuer 快照。
     * 并发去重互斥范围：无，返回不可变集合副本。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public static java.util.Set<String> getAllowedIssuers() {
        return ALLOWED_ISSUERS;
    }

    /**
     * 验证 scope 字符集。
     * 并发去重互斥范围：无，仅正则匹配。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public static boolean isValidScope(String scope) {
        if (scope == null || scope.isEmpty()) {
            return true;
        }
        String[] parts = scope.split(" ");
        for (String part : parts) {
            if (!part.isEmpty() && !part.matches(SCOPE_CHARSET_PATTERN)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 计算规范化 scope（排序、去重）。
     * 并发去重互斥范围：无，仅字符串处理。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：O(n log n)，n 为 scope 个数。
     */
    public static String normalizeScope(String scope) {
        if (scope == null || scope.isEmpty()) {
            return "";
        }
        java.util.Set<String> normalized = new java.util.TreeSet<>();
        for (String part : scope.split(" ")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                normalized.add(trimmed);
            }
        }
        return String.join(" ", normalized);
    }
}
