package com.devtools.oauth2cc;

import java.time.Instant;

/**
 * HTTP API 响应包装。
 * 线程安全：record 不可变，线程安全。
 */
public record OAuth2CcApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    /**
     * 创建成功响应。
     * 并发去重互斥范围：无。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public static <T> OAuth2CcApiResponse<T> success(T data) {
        return new OAuth2CcApiResponse<>(true, data, null, null);
    }

    /**
     * 创建错误响应。
     * 并发去重互斥范围：无。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public static <T> OAuth2CcApiResponse<T> error(String errorCode, String errorMessage) {
        return new OAuth2CcApiResponse<>(false, null, errorCode, errorMessage);
    }

    /**
     * 成功令牌结果视图。
     */
    public record TokenResultView(
            String accessToken,
            String tokenType,
            int expiresIn,
            String issuedAt,
            String expiresAt,
            String scope,
            String cacheKey,
            boolean fromCache,
            boolean refreshed,
            int concurrentRequestsMerged
    ) {
        /**
         * 从服务层结果创建视图。
         * 并发去重互斥范围：无。
         * 时钟 skew 假设：无。
         * 最坏情况单次刷新链路上界：无。
         */
        public static TokenResultView from(TokenResult result) {
            return new TokenResultView(
                    result.accessToken(),
                    result.tokenType(),
                    result.expiresIn(),
                    result.issuedAt() != null ? result.issuedAt().toString() : null,
                    result.expiresAt() != null ? result.expiresAt().toString() : null,
                    result.scope(),
                    result.cacheKey(),
                    result.fromCache(),
                    result.refreshed(),
                    result.concurrentRequestsMerged()
            );
        }
    }
}
