package com.devtools.helmvalues;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Helm Values 合并错误响应体。
 * 用于 HTTP 4xx/5xx 响应体，包含错误码、详细信息与键路径定位。
 */
public record HelmValuesErrorResponse(
        @JsonProperty("success") boolean success,
        @JsonProperty("errorCode") String errorCode,
        @JsonProperty("message") String message,
        @JsonProperty("detail") String detail,
        @JsonProperty("keyPath") String keyPath,
        @JsonProperty("mergeRulesVersion") String mergeRulesVersion
) {

    /**
     * 中文说明：从异常创建错误响应。
     * 自动填充 mergeRulesVersion，便于发布闸门审计对齐。
     */
    public static HelmValuesErrorResponse of(HelmValuesException ex) {
        return new HelmValuesErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                ex.getKeyPath(),
                HelmValuesLimits.MERGE_RULES_VERSION
        );
    }
}
