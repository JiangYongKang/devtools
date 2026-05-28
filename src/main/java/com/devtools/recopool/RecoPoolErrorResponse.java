package com.devtools.recopool;

/**
 * 推荐池曝光计数错误响应体。
 * 含可信度字段：区分「未曝光」与「计数失败降级允许」，
 * 禁止将两种场景混为同一结果码而不带可信度。
 * credibility 取值：HIGH（确定性结果）、LOW（降级允许，计数失败）。
 */
public record RecoPoolErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail,
        String ruleVersion,
        String credibility) {

    public static RecoPoolErrorResponse of(RecoPoolException ex) {
        String credibility = switch (ex.getErrorCode()) {
            case REDIS_SIMULATED_FAILURE -> "LOW";
            default -> "HIGH";
        };
        return new RecoPoolErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                RecoPoolLimits.RULE_VERSION,
                credibility);
    }
}
