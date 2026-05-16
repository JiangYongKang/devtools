package com.devtools.imagebatch;

/**
 * 水印叠加模式。
 * 
 * 契约：
 * - 平铺或单点两种模式
 * - 与 DOC 一致
 * 
 * 线程安全：枚举不可变，多线程安全
 */
public enum WatermarkMode {

    /**
     * 单点水印。
     * 在指定位置叠加一个水印
     */
    SINGLE,

    /**
     * 平铺水印。
     * 以网格形式平铺整个图像
     */
    TILED;

    /**
     * 从字符串解析。
     * 最坏情况复杂度：O(1)
     */
    public static WatermarkMode fromString(String value) {
        if (value == null) return SINGLE;
        return switch (value.toUpperCase()) {
            case "SINGLE" -> SINGLE;
            case "TILED", "GRID" -> TILED;
            default -> SINGLE;
        };
    }
}
