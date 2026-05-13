package com.devtools.oauth2cc;

/**
 * HTTP API 令牌请求。
 * 线程安全：record 不可变，线程安全。
 */
public record OAuth2CcApiRequest(
        String issuer,
        String clientId,
        String clientSecret,
        String scope,
        Integer credVersion,
        Boolean forceRefresh,
        Integer cacheTtlSeconds,
        Integer refreshWindowSeconds
) {

    /**
     * 转换为服务层请求。
     * 并发去重互斥范围：无，仅值对象转换。
     * 时钟 skew 假设：使用默认值。
     * 最坏情况单次刷新链路上界：无。
     * 缓存键材料拼接不在这里进行，委托给 Service 层同源计算。
     */
    public TokenRequest toServiceRequest() {
        return new TokenRequest(
                issuer,
                clientId,
                clientSecret,
                scope,
                credVersion != null ? credVersion : 0,
                Boolean.TRUE.equals(forceRefresh),
                cacheTtlSeconds != null ? cacheTtlSeconds : IssuerConfigSnapshot.DEFAULT_CACHE_TTL_SECONDS,
                refreshWindowSeconds != null ? refreshWindowSeconds : IssuerConfigSnapshot.DEFAULT_REFRESH_WINDOW_SECONDS
        );
    }
}
