package com.devtools.imagebatch;

/**
 * 预算配置。
 * 
 * 契约：
 * - 硬上界，禁止静默降级
 * - 与 DOC_081 一致
 * 
 * 线程安全：记录不可变，多线程安全
 */
public record BudgetConfig(
        /**
         * 单任务最大子项数量。
         */
        int maxItemsPerJob,

        /**
         * 单对象最大像素数（width * height）。
         */
        long maxPixelsPerItem,

        /**
         * 单任务总像素预算。
         */
        long maxTotalPixelsPerJob,

        /**
         * 水印素材最大字节数。
         */
        int maxWatermarkAssetBytes,

        /**
         * 嵌套归档/容器探测最大深度。
         */
        int maxContainerProbeDepth,

        /**
         * 单对象处理超时（毫秒）。
         */
        long itemTimeoutMs,

        /**
         * 单任务总超时（毫秒）。
         */
        long jobTimeoutMs
) {

    /**
     * 默认预算配置。
     * 与 DOC_081 一致
     */
    public static BudgetConfig defaultConfig() {
        return new BudgetConfig(
                100,
                33_177_600L,
                500_000_000L,
                524_288,
                3,
                60_000L,
                300_000L
        );
    }
}
