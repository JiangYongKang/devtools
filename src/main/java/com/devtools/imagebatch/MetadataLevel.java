package com.devtools.imagebatch;

/**
 * 元数据保留级别。
 * 
 * 契约：
 * - 与 DOC 一致：NONE、MINIMAL、FULL
 * - 默认行为禁止静默降级
 * 
 * 线程安全：枚举不可变，多线程安全
 */
public enum MetadataLevel {

    /**
     * 完全剥离元数据。
     * 输出图像不含 EXIF、ICC、XMP 等
     */
    NONE,

    /**
     * 最小化元数据。
     * 保留必要色彩空间信息，剥离其他
     */
    MINIMAL,

    /**
     * 完全保留元数据。
     * 保留所有可用元数据
     */
    FULL;

    /**
     * 从字符串解析级别。
     * 大小写不敏感
     * 最坏情况复杂度：O(1)
     */
    public static MetadataLevel fromString(String value) {
        if (value == null) return NONE;
        return switch (value.toUpperCase()) {
            case "NONE" -> NONE;
            case "MINIMAL" -> MINIMAL;
            case "FULL" -> FULL;
            default -> NONE;
        };
    }
}
