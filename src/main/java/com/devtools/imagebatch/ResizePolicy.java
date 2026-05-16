package com.devtools.imagebatch;

/**
 * 缩放策略配置。
 * 
 * 契约：
 * - 长边上限、裁切框、保持宽高比语义
 * - 与 DOC_081 一致
 * 
 * 线程安全：记录不可变，多线程安全
 */
public record ResizePolicy(
        /**
         * 长边像素上限。
         * null 表示不缩放
         */
        Integer maxLongEdgePixels,

        /**
         * 裁切框 X 坐标（左上角）。
         * null 表示不裁切
         */
        Integer cropX,

        /**
         * 裁切框 Y 坐标（左上角）。
         */
        Integer cropY,

        /**
         * 裁切框宽度。
         */
        Integer cropWidth,

        /**
         * 裁切框高度。
         */
        Integer cropHeight,

        /**
         * 是否保持宽高比。
         * 默认 true
         */
        Boolean maintainAspectRatio
) {

    /**
     * 默认缩放策略。
     * 不缩放、不裁切、保持宽高比
     */
    public static ResizePolicy defaultPolicy() {
        return new ResizePolicy(null, null, null, null, null, true);
    }

    /**
     * 是否配置了裁切。
     * 最坏情况复杂度：O(1)
     */
    public boolean hasCrop() {
        return cropX != null && cropY != null && cropWidth != null && cropHeight != null;
    }

    /**
     * 获取实际的保持宽高比标志。
     * null 视为 true
     * 最坏情况复杂度：O(1)
     */
    public boolean actualMaintainAspectRatio() {
        return maintainAspectRatio == null || maintainAspectRatio;
    }
}
