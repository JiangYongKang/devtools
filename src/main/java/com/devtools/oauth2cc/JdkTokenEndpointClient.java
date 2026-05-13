package com.devtools.oauth2cc;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 基于 JDK HttpClient 的授权服务器客户端实现。
 * 线程安全：HttpClient 是线程安全的，此类无可变状态。
 */
public class JdkTokenEndpointClient implements TokenEndpointClient {

    private static final int DEFAULT_TIMEOUT_SECONDS = 30;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final HttpClient httpClient;
    private final int timeoutSeconds;
    private final String tokenEndpointPath;

    /**
     * 创建默认客户端。
     * 并发去重互斥范围：无，HttpClient 线程安全。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：HTTP 请求超时 + 处理时间。
     */
    public JdkTokenEndpointClient() {
        this(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(DEFAULT_TIMEOUT_SECONDS))
                .build(), DEFAULT_TIMEOUT_SECONDS, "/oauth2/token");
    }

    /**
     * 创建自定义客户端。
     * 并发去重互斥范围：无，HttpClient 线程安全。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：HTTP 请求超时 + 处理时间。
     */
    public JdkTokenEndpointClient(HttpClient httpClient, int timeoutSeconds, String tokenEndpointPath) {
        this.httpClient = httpClient;
        this.timeoutSeconds = timeoutSeconds;
        this.tokenEndpointPath = tokenEndpointPath;
    }

    @Override
    public TokenEndpointResponse fetchToken(String issuer, String clientId, String clientSecret, String scope)
            throws OAuth2CcException {
        try {
            String tokenEndpoint = issuer + tokenEndpointPath;

            String body;
            if (scope == null || scope.isEmpty()) {
                body = "grant_type=client_credentials";
            } else {
                body = "grant_type=client_credentials&scope=" + java.net.URLEncoder.encode(scope, StandardCharsets.UTF_8);
            }

            String authHeader = "Basic " + Base64.getEncoder().encodeToString(
                    (clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8)
            );

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(tokenEndpoint))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .header("Authorization", authHeader)
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                Map<String, Object> json = OBJECT_MAPPER.readValue(response.body(), HashMap.class);
                String accessToken = (String) json.get("access_token");
                String tokenType = (String) json.get("token_type");
                Number expiresInNum = (Number) json.get("expires_in");
                int expiresIn = expiresInNum != null ? expiresInNum.intValue() : 3600;
                String returnedScope = (String) json.get("scope");

                if (accessToken == null) {
                    throw new OAuth2CcException("TOKEN_RESPONSE_MALFORMED",
                            "Token response missing access_token");
                }

                return new TokenEndpointResponse(accessToken, tokenType, expiresIn,
                        returnedScope != null ? returnedScope : scope);
            } else if (response.statusCode() == 401 || response.statusCode() == 403) {
                throw new OAuth2CcException("CREDENTIALS_REJECTED",
                        "Authorization server rejected credentials", response.statusCode());
            } else {
                throw new OAuth2CcException("TOKEN_ENDPOINT_ERROR",
                        "Token endpoint returned status " + response.statusCode(), response.statusCode());
            }
        } catch (java.net.ConnectException e) {
            throw new OAuth2CcException("TOKEN_ENDPOINT_UNREACHABLE",
                    "Cannot connect to token endpoint");
        } catch (java.net.http.HttpTimeoutException e) {
            throw new OAuth2CcException("TOKEN_ENDPOINT_TIMEOUT",
                    "Token endpoint request timed out");
        } catch (OAuth2CcException e) {
            throw e;
        } catch (Exception e) {
            throw new OAuth2CcException("TOKEN_FETCH_FAILED",
                    "Failed to fetch token: " + e.getMessage());
        }
    }
}
