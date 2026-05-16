package com.devtools.imagebatch;

/**
 * 支持的色彩空间。
 * 
 * 契约：
 * - 与 DOC 一致，不支持的色彩空间显式报告
 * - 色彩空间降级规则与 DOC 对齐
 * 
 * 线程安全：枚举不可变，多线程安全
 */
public enum ColorSpace {

    /**
     * sRGB 色彩空间。
     * 网络标准，广泛支持
     */
    SRGB,

    /**
     * Adobe RGB 色彩空间。
     * 专业摄影常用
     */
    ADOBE_RGB,

    /**
     * CMYK 色彩空间。
     * 印刷用
     */
    CMYK,

    /**
     * 灰度色彩空间。
     */
    GRAYSCALE;

    /**
     * 判断是否可降级到目标空间。
     * 回退路径副作用：可能导致色域压缩
     * 最坏情况复杂度：O(1)
     */
    public boolean canDowngradeTo(ColorSpace target) {
        if (this == target) return true;
        if (target == SRGB) return true;
        if (target == GRAYSCALE) return this == SRGB;
        return false;
    }

    /**
     * 从字符串解析。
     * 大小写不敏感
     * 最坏情况复杂度：O(1)
     */
    public static ColorSpace fromString(String value) {
        if (value == null) return SRGB;
        return switch (value.toUpperCase()) {
            case "SRGB", "RGB" -> SRGB;
            case "ADOBE_RGB", "ADOBE" -> ADOBE_RGB;
            case "CMYK" -> CMYK;
            case "GRAYSCALE", "GRAY", "GREY" -> GRAYSCALE;
            default -> SRGB;
        };
    }
}
