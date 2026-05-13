package com.devtools.oauth2cc;

/**
 * 服务层令牌请求。
 * 线程安全：record 不可变，线程安全。
 */
public record TokenRequest(
        String issuer,
        String clientId,
        String clientSecret,
        String scope,
        int credVersion,
        boolean forceRefresh,
        int cacheTtlSeconds,
        int refreshWindowSeconds
) {

    /**
     * 创建默认参数的令牌请求。
     * 并发去重互斥范围：无，仅构造值对象。
     * 时钟 skew 假设：使用默认值。
     * 最坏情况单次刷新链路上界：无。
     */
    public static TokenRequest create(String issuer, String clientId, String clientSecret, String scope) {
        return new TokenRequest(
                issuer,
                clientId,
                clientSecret,
                scope,
                0,
                false,
                IssuerConfigSnapshot.DEFAULT_CACHE_TTL_SECONDS,
                IssuerConfigSnapshot.DEFAULT_REFRESH_WINDOW_SECONDS
        );
    }

    /**
     * 创建带强制刷新的令牌请求。
     * 并发去重互斥范围：无，仅构造值对象。
     * 时钟 skew 假设：使用默认值。
     * 最坏情况单次刷新链路上界：无。
     */
    public static TokenRequest createForceRefresh(String issuer, String clientId, String clientSecret, String scope) {
        return new TokenRequest(
                issuer,
                clientId,
                clientSecret,
                scope,
                0,
                true,
                IssuerConfigSnapshot.DEFAULT_CACHE_TTL_SECONDS,
                IssuerConfigSnapshot.DEFAULT_REFRESH_WINDOW_SECONDS
        );
    }
}
