package com.devtools.oauth2cc;

/**
 * 授权服务器 HTTP 客户端接口。
 * 线程安全：实现类应为无状态或线程安全。
 */
public interface TokenEndpointClient {

    /**
     * 向授权服务器请求令牌。
     * 并发去重互斥范围：无，由上层负责。
     * 时钟 skew 假设：无，返回的 expires_in 由授权服务器决定。
     * 最坏情况单次刷新链路上界：单次 HTTP 请求 + 超时。
     *
     * @param issuer 授权服务器 issuer
     * @param clientId 客户端 ID
     * @param clientSecret 客户端密钥（敏感，不落日志）
     * @param scope 请求的 scope
     * @return 令牌端点响应
     * @throws OAuth2CcException 当请求失败时抛出
     */
    TokenEndpointResponse fetchToken(String issuer, String clientId, String clientSecret, String scope)
            throws OAuth2CcException;

    /**
     * 令牌端点响应。
     */
    record TokenEndpointResponse(
            String accessToken,
            String tokenType,
            int expiresIn,
            String scope
    ) {}
}
