package com.devtools.imagebatch;

/**
 * 水印策略配置。
 * 
 * 契约：
 * - 平铺或单点模式
 * - 透明度与色彩空间约束
 * - 与 DOC_081 一致
 * 
 * 线程安全：记录不可变，多线程安全
 */
public record WatermarkPolicy(
        /**
         * 水印模式。
         */
        WatermarkMode mode,

        /**
         * 水印素材引用 ID。
         * 用于从素材存储加载
         */
        String assetId,

        /**
         * 透明度（0.0 - 1.0）。
         * 1.0 表示完全不透明
         */
        Float opacity,

        /**
         * 水印目标色彩空间。
         * null 表示跟随原图
         */
        ColorSpace targetColorSpace,

        /**
         * 单点模式 X 偏移（相对于目标图宽度的比例，0.0-1.0）。
         */
        Float positionXRatio,

        /**
         * 单点模式 Y 偏移（相对于目标图高度的比例，0.0-1.0）。
         */
        Float positionYRatio,

        /**
         * 平铺模式水平间距（像素）。
         */
        Integer tileGapX,

        /**
         * 平铺模式垂直间距（像素）。
         */
        Integer tileGapY,

        /**
         * 平铺模式旋转角度（度）。
         */
        Float tileRotationDegrees
) {

    /**
     * 默认透明度。
     */
    public static final float DEFAULT_OPACITY = 0.5f;

    /**
     * 获取实际透明度。
     * 最坏情况复杂度：O(1)
     */
    public float actualOpacity() {
        return opacity != null ? opacity : DEFAULT_OPACITY;
    }

    /**
     * 获取实际模式。
     * 最坏情况复杂度：O(1)
     */
    public WatermarkMode actualMode() {
        return mode != null ? mode : WatermarkMode.SINGLE;
    }
}
