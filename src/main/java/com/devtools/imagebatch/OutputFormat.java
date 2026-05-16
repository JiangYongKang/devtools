package com.devtools.imagebatch;

/**
 * 支持的输出格式。
 * 
 * 契约：
 * - 与 DOC 一致的格式族
 * - 不支持的格式显式报告
 * 
 * 线程安全：枚举不可变，多线程安全
 */
public enum OutputFormat {

    JPEG,
    PNG,
    WEBP,
    GIF,
    TIFF;

    /**
     * 判断是否支持透明度通道。
     * 最坏情况复杂度：O(1)
     */
    public boolean supportsTransparency() {
        return this == PNG || this == WEBP;
    }

    /**
     * 从字符串解析。
     * 最坏情况复杂度：O(1)
     */
    public static OutputFormat fromString(String value) {
        if (value == null) return JPEG;
        return switch (value.toUpperCase()) {
            case "JPEG", "JPG" -> JPEG;
            case "PNG" -> PNG;
            case "WEBP" -> WEBP;
            case "GIF" -> GIF;
            case "TIFF", "TIF" -> TIFF;
            default -> JPEG;
        };
    }
}
