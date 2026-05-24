package com.devtools.k8smanifest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Kubernetes 清单校验 HTTP 响应体。
 * 包含资源校验结果、诊断信息、schema 版本信息。
 *
 * 字段命名空间与其他任务包无复写：
 * - 本任务使用 resources/diagnostics/schemaVersion 字段
 * - 禁止跨包复写字段命名空间
 */
public record K8sManifestApiResponse(
        @JsonProperty("manifestId") String manifestId,
        @JsonProperty("schemaVersion") String schemaVersion,
        @JsonProperty("schemaCompleteness") String schemaCompleteness,
        @JsonProperty("schemaConfidence") String schemaConfidence,
        @JsonProperty("validationRulesVersion") String validationRulesVersion,
        @JsonProperty("totalResources") int totalResources,
        @JsonProperty("totalDiagnostics") int totalDiagnostics,
        @JsonProperty("resources") List<ResourceResult> resources,
        @JsonProperty("success") boolean success
) {
    /**
     * 中文说明：单资源校验结果。
     * 包含资源标识、诊断列表、最大嵌套深度。
     * 最坏情况资源数上界：MAX_RESOURCES_PER_MANIFEST。
     */
    public record ResourceResult(
            @JsonProperty("resourceIndex") int resourceIndex,
            @JsonProperty("apiVersion") String apiVersion,
            @JsonProperty("kind") String kind,
            @JsonProperty("name") String name,
            @JsonProperty("isSupported") boolean isSupported,
            @JsonProperty("maxDepth") int maxDepth,
            @JsonProperty("diagnostics") List<Diagnostic> diagnostics
    ) {
    }

    /**
     * 中文说明：诊断信息。
     * 包含 JSON Pointer 路径、严重级别、代码、消息、缺失必填 witness。
     * severity 分级：ERROR（阻断）/ WARNING（告警），禁止混为同一级别。
     */
    public record Diagnostic(
            @JsonProperty("path") String path,
            @JsonProperty("severity") String severity,
            @JsonProperty("code") String code,
            @JsonProperty("message") String message,
            @JsonProperty("missingField") String missingField
    ) {
    }
}
