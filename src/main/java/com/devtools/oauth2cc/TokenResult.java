package com.devtools.oauth2cc;

import java.time.Instant;

/**
 * 服务层令牌响应。
 * 线程安全：record 不可变，线程安全。
 */
public record TokenResult(
        boolean success,
        String accessToken,
        String tokenType,
        int expiresIn,
        Instant issuedAt,
        Instant expiresAt,
        String scope,
        String cacheKey,
        boolean fromCache,
        boolean refreshed,
        int concurrentRequestsMerged,
        String errorCode,
        String errorMessage
) {

    /**
     * 创建成功响应。
     * 并发去重互斥范围：无，仅构造值对象。
     * 时钟 skew 假设：使用传入的时间。
     * 最坏情况单次刷新链路上界：无。
     */
    public static TokenResult success(
            String accessToken,
            String tokenType,
            int expiresIn,
            Instant issuedAt,
            String scope,
            String cacheKey,
            boolean fromCache,
            boolean refreshed,
            int concurrentRequestsMerged
    ) {
        return new TokenResult(
                true,
                accessToken,
                tokenType != null ? tokenType : "Bearer",
                expiresIn,
                issuedAt,
                issuedAt.plusSeconds(expiresIn),
                scope,
                cacheKey,
                fromCache,
                refreshed,
                concurrentRequestsMerged,
                null,
                null
        );
    }

    /**
     * 创建失败响应。
     * 并发去重互斥范围：无，仅构造值对象。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public static TokenResult error(String errorCode, String errorMessage) {
        return new TokenResult(
                false,
                null,
                null,
                0,
                null,
                null,
                null,
                null,
                false,
                false,
                0,
                errorCode,
                errorMessage
        );
    }
}
