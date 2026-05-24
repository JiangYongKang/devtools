package com.devtools.k8smanifest;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Kubernetes 清单校验错误响应体。
 * 用于 HTTP 异常响应格式统一。
 */
public record K8sManifestErrorResponse(
        @JsonProperty("errorCode") String errorCode,
        @JsonProperty("message") String message,
        @JsonProperty("detail") String detail
) {
    public static K8sManifestErrorResponse of(K8sManifestException ex) {
        return new K8sManifestErrorResponse(
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
