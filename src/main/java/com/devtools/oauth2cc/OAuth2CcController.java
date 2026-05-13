package com.devtools.oauth2cc;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST 控制器：暴露 OAuth2 客户端凭证流令牌获取 HTTP 接口。
 * 线程安全：Spring MVC 控制器默认单例，委托给无状态 Service，线程安全。
 * 只读 issuer 配置快照：通过 Service 层和 IssuerConfigSnapshot 访问，不复制第二套。
 * 缓存键材料拼接：不在这里进行，完全委托给 Service 层同源计算。
 */
@RestController
@RequestMapping("/api/oauth2cc")
public class OAuth2CcController {

    private final OAuth2CcService oauth2CcService;

    /**
     * 创建控制器实例。
     * 并发去重互斥范围：无。
     * 时钟 skew 假设：由 Service 层处理。
     * 最坏情况单次刷新链路上界：由 Service 层决定。
     */
    public OAuth2CcController() {
        this.oauth2CcService = new OAuth2CcService();
    }

    /**
     * 用于测试的构造函数，允许注入自定义 Service。
     * 并发去重互斥范围：无。
     * 时钟 skew 假设：由 Service 层处理。
     * 最坏情况单次刷新链路上界：由 Service 层决定。
     */
    public OAuth2CcController(OAuth2CcService service) {
        this.oauth2CcService = service;
    }

    /**
     * 获取访问令牌。
     * 并发去重互斥范围：相同 cacheKey 内由 Service 层合并，不同 key 并行。
     * 时钟 skew 假设：Service 层扣除 CLOCK_SKEW_SECONDS=30。
     * 最坏情况单次刷新链路上界：HTTP 请求超时（默认 30s）+ 处理时间。
     * 敏感材料不落日志契约：clientSecret 仅在请求体中，不记录到日志；accessToken 仅在响应中返回，
     *   调用方需自行决定是否记录；本层不主动记录任何敏感材料。
     */
    @PostMapping("/token")
    public ResponseEntity<OAuth2CcApiResponse<OAuth2CcApiResponse.TokenResultView>> getToken(
            @RequestBody OAuth2CcApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(OAuth2CcApiResponse.error("NULL_INPUT", "Request body is required"));
            }

            TokenRequest serviceRequest = request.toServiceRequest();
            TokenResult result = oauth2CcService.getToken(serviceRequest);

            OAuth2CcApiResponse.TokenResultView view =
                    OAuth2CcApiResponse.TokenResultView.from(result);

            return ResponseEntity.ok(OAuth2CcApiResponse.success(view));

        } catch (OAuth2CcException e) {
            HttpStatus status = switch (e.getHttpStatus()) {
                case 401 -> HttpStatus.UNAUTHORIZED;
                case 403 -> HttpStatus.FORBIDDEN;
                case 500 -> HttpStatus.INTERNAL_SERVER_ERROR;
                case 502 -> HttpStatus.BAD_GATEWAY;
                case 504 -> HttpStatus.GATEWAY_TIMEOUT;
                default -> HttpStatus.BAD_REQUEST;
            };
            return ResponseEntity.status(status)
                    .body(OAuth2CcApiResponse.error(e.getErrorCode(), e.getErrorMessage()));
        }
    }

    /**
     * 健康检查端点。
     * 并发去重互斥范围：无。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    @GetMapping("/health")
    public ResponseEntity<OAuth2CcApiResponse<HealthView>> health() {
        HealthView view = new HealthView(
                "UP",
                oauth2CcService.getCacheSize(),
                IssuerConfigSnapshot.MAX_ISSUER_SCOPE_COMBINATIONS
        );
        return ResponseEntity.ok(OAuth2CcApiResponse.success(view));
    }

    /**
     * 健康检查视图。
     */
    public record HealthView(
            String status,
            int cacheSize,
            int maxCacheSize
    ) {}
}
