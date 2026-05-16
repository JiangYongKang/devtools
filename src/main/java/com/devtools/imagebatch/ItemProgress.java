package com.devtools.imagebatch;

/**
 * 子项处理进度。
 * 
 * 契约：
 * - 状态与父任务关联
 * - 可聚合为任务级进度
 * 
 * 线程安全：记录不可变，多线程安全
 */
public record ItemProgress(
        /**
         * 子项 ID。
         */
        String itemId,

        /**
         * 输入摘要。
         */
        String inputDigest,

        /**
         * 当前状态。
         */
        ItemStatus status,

        /**
         * 已处理像素数。
         */
        long processedPixels,

        /**
         * 总像素数（预估）。
         */
        long totalPixels,

        /**
         * 输出引用（成功时）。
         */
        String outputStorageRef,

        /**
         * 输出摘要（成功时）。
         */
        String outputDigest,

        /**
         * 错误码（失败时）。
         */
        String errorCode,

        /**
         * 错误信息（失败时）。
         */
        String errorMessage,

        /**
         * 开始时间戳（毫秒）。
         */
        Long startedAtMs,

        /**
         * 完成时间戳（毫秒）。
         */
        Long completedAtMs
) {

    /**
     * 创建初始进度（排队中）。
     * 最坏情况复杂度：O(1)
     */
    public static ItemProgress queued(String itemId, String inputDigest, long totalPixels) {
        return new ItemProgress(
                itemId, inputDigest, ItemStatus.QUEUED,
                0, totalPixels, null, null, null, null, null, null
        );
    }

    /**
     * 是否完成。
     * 最坏情况复杂度：O(1)
     */
    public boolean isCompleted() {
        return status != null && status.isTerminal();
    }

    /**
     * 是否成功。
     * 最坏情况复杂度：O(1)
     */
    public boolean isSuccess() {
        return status == ItemStatus.SUCCEEDED;
    }
}
