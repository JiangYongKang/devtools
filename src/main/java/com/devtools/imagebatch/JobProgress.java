package com.devtools.imagebatch;

import java.util.List;

/**
 * 任务进度聚合。
 * 
 * 契约：
 * - 禁止返回与子项聚合不一致的成功计数
 * - 状态语义明确，面向运营与风控
 * 
 * 线程安全：记录不可变，多线程安全
 */
public record JobProgress(
        /**
         * 任务 ID。
         */
        String jobId,

        /**
         * 策略指纹。
         */
        String policyFingerprint,

        /**
         * 任务状态。
         */
        JobStatus status,

        /**
         * 总子项数。
         */
        int totalItems,

        /**
         * 排队中子项数。
         */
        int queuedItems,

        /**
         * 处理中子项数。
         */
        int processingItems,

        /**
         * 成功子项数。
         */
        int succeededItems,

        /**
         * 失败子项数。
         */
        int failedItems,

        /**
         * 跳过子项数。
         */
        int skippedItems,

        /**
         * 取消子项数。
         */
        int cancelledItems,

        /**
         * 已处理总像素数。
         */
        long processedPixels,

        /**
         * 总像素预算（预估）。
         */
        long totalPixels,

        /**
         * 子项进度详情。
         */
        List<ItemProgress> itemProgresses,

        /**
         * 创建时间戳。
         */
        long createdAtMs,

        /**
         * 开始时间戳。
         */
        Long startedAtMs,

        /**
         * 完成时间戳。
         */
        Long completedAtMs
) {

    /**
     * 校验聚合一致性。
     * 禁止子项计数与总览不一致
     * 最坏情况复杂度：O(N)，N 为子项数
     */
    public boolean isConsistent() {
        int sum = queuedItems + processingItems + succeededItems + failedItems + skippedItems + cancelledItems;
        return sum == totalItems;
    }
}
