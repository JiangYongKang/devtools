package com.devtools.uploadmime.api;

import java.util.List;

/**
 * 上传 MIME 校验 HTTP API 响应。
 * 
 * 契约：
 * - 响应结构与 DOC 一致
 * - 冲突显式报告，可对账
 * 
 * 线程安全：不可变记录，并发安全
 */
public record UploadMimeApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage,
        String errorDetail
) {

    /**
     * 成功响应。
     * 常量时间构造
     * 最坏情况复杂度：O(1)
     */
    public static <T> UploadMimeApiResponse<T> success(T data) {
        return new UploadMimeApiResponse<>(true, data, null, null, null);
    }

    /**
     * 错误响应。
     * 常量时间构造，错误码与 DOC 一致
     * 最坏情况复杂度：O(1)
     */
    public static <T> UploadMimeApiResponse<T> error(String errorCode, String errorMessage) {
        return new UploadMimeApiResponse<>(false, null, errorCode, errorMessage, null);
    }

    /**
     * 带详情的错误响应。
     * 用于对账和可重试提示
     * 最坏情况复杂度：O(1)
     */
    public static <T> UploadMimeApiResponse<T> error(String errorCode, String errorMessage, String errorDetail) {
        return new UploadMimeApiResponse<>(false, null, errorCode, errorMessage, errorDetail);
    }

    /**
     * 校验结果数据。
     * 与 DOC 字段表一致
     * 最坏情况复杂度：O(1)
     */
    public record CheckResult(
            boolean allowed,
            String policyVersion,
            String detectedMimeType,
            String declaredMimeType,
            String conflictStatus,
            String rejectionReason,
            String retryHint,
            List<String> violatedRules
    ) {
    }

    /**
     * 策略元信息。
     * 用于 CDN 与网关双重校验对齐
     * 最坏情况复杂度：O(1)
     */
    public record PolicyMeta(
            String policyVersion,
            String magicTableVersion,
            long maxContentLengthBytes,
            int maxChunkCount,
            int maxProbeDepth,
            List<String> allowedExtensions
    ) {
    }
}
