package com.devtools.imagebatch.api;

import java.util.List;

/**
 * HTTP API 响应记录。
 * 
 * 契约：
 * - 成功/失败双路径结构清晰
 * - 错误体包含策略指纹和可重试边界
 * 
 * 线程安全：记录不可变，多线程安全
 */
public record ImageBatchApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage,
        String errorDetail,
        String policyFingerprint,
        Boolean retryable
) {

    /**
     * 成功响应。
     * 最坏情况复杂度：O(1)
     */
    public static <T> ImageBatchApiResponse<T> success(T data) {
        return new ImageBatchApiResponse<>(true, data, null, null, null, null, null);
    }

    /**
     * 错误响应。
     * 最坏情况复杂度：O(1)
     */
    public static <T> ImageBatchApiResponse<T> error(String errorCode, String errorMessage) {
        return new ImageBatchApiResponse<>(false, null, errorCode, errorMessage, null, null, null);
    }

    /**
     * 带详情的错误响应。
     * 最坏情况复杂度：O(1)
     */
    public static <T> ImageBatchApiResponse<T> error(String errorCode, String errorMessage, String errorDetail) {
        return new ImageBatchApiResponse<>(false, null, errorCode, errorMessage, errorDetail, null, null);
    }

    /**
     * 带策略指纹的错误响应。
     * 最坏情况复杂度：O(1)
     */
    public static <T> ImageBatchApiResponse<T> error(
            String errorCode,
            String errorMessage,
            String errorDetail,
            String policyFingerprint,
            Boolean retryable
    ) {
        return new ImageBatchApiResponse<>(false, null, errorCode, errorMessage, errorDetail, policyFingerprint, retryable);
    }

    /**
     * 任务提交响应数据。
     */
    public record SubmitResult(
            String jobId,
            String policyFingerprint,
            int totalItems,
            long estimatedTotalPixels
    ) {
    }

    /**
     * 任务进度响应数据。
     */
    public record ProgressResult(
            String jobId,
            String policyFingerprint,
            String status,
            int totalItems,
            int queuedItems,
            int processingItems,
            int succeededItems,
            int failedItems,
            int skippedItems,
            int cancelledItems,
            long processedPixels,
            long totalPixels,
            List<ItemProgressResult> itemProgresses,
            long createdAtMs,
            Long startedAtMs,
            Long completedAtMs
    ) {
    }

    /**
     * 子项进度响应数据。
     */
    public record ItemProgressResult(
            String itemId,
            String inputDigest,
            String status,
            long processedPixels,
            long totalPixels,
            String outputStorageRef,
            String outputDigest,
            String errorCode,
            String errorMessage
    ) {
    }

    /**
     * 取消结果。
     */
    public record CancelResult(
            String jobId,
            boolean cancelled,
            String currentStatus
    ) {
    }

    /**
     * 预算元信息。
     */
    public record BudgetMeta(
            int maxItemsPerJob,
            long maxPixelsPerItem,
            long maxTotalPixelsPerJob,
            int maxWatermarkAssetBytes,
            int maxContainerProbeDepth,
            String policyVersion
    ) {
    }
}
