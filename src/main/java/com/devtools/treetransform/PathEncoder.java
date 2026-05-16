package com.devtools.treetransform;

import java.util.ArrayList;
import java.util.List;

public class PathEncoder {

    /**
     * 编码路径段列表为单个字符串路径。
     * 遍历序稳定性：按输入列表顺序拼接，顺序不变。
     * 最坏情况内存峰值：O(n)，其中n为路径段总字符数。
     * 不可变输入假设：输入列表和各段字符串在编码过程中不被修改。
     * 转义规则：
     *   - 点号(.)转义为 \\.
     *   - 反斜杠(\\)转义为 \\\\
     *   - 方括号([])用于数组下标，如 [0], [1]
     */
    public static String encode(List<String> segments) {
        if (segments == null || segments.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segments.size(); i++) {
            String segment = segments.get(i);
            if (i > 0) {
                sb.append(TreeTransformConfig.PATH_SEPARATOR);
            }
            sb.append(escapeSegment(segment));
        }
        return sb.toString();
    }

    /**
     * 解码字符串路径为路径段列表。
     * 遍历序稳定性：解码后列表顺序与编码前一致。
     * 最坏情况内存峰值：O(n)，其中n为路径总字符数。
     * 不可变输入假设：输入字符串在解码过程中不被修改。
     * 稀疏数组与null占位：数组下标段格式为 [index]，index为非负整数。
     */
    public static List<String> decode(String path) {
        List<String> segments = new ArrayList<>();
        if (path == null || path.isEmpty()) {
            return segments;
        }
        StringBuilder currentSegment = new StringBuilder();
        int i = 0;
        while (i < path.length()) {
            char c = path.charAt(i);
            if (c == TreeTransformConfig.ESCAPE_CHAR) {
                if (i + 1 < path.length()) {
                    char next = path.charAt(i + 1);
                    currentSegment.append(next);
                    i += 2;
                } else {
                    throw new TreeTransformException("INVALID_PATH",
                            "路径末尾存在无效转义符: " + path);
                }
            } else if (c == TreeTransformConfig.SEPARATOR_CHAR) {
                segments.add(currentSegment.toString());
                currentSegment.setLength(0);
                i++;
            } else {
                currentSegment.append(c);
                i++;
            }
        }
        segments.add(currentSegment.toString());
        return segments;
    }

    /**
     * 判断路径段是否为数组下标格式。
     * 数组下标格式: [0], [1], [123] 等非负整数。
     */
    public static boolean isArrayIndex(String segment) {
        if (segment == null || segment.length() < 3) {
            return false;
        }
        if (segment.charAt(0) != TreeTransformConfig.ARRAY_START_CHAR
                || segment.charAt(segment.length() - 1) != TreeTransformConfig.ARRAY_END_CHAR) {
            return false;
        }
        String inner = segment.substring(1, segment.length() - 1);
        if (inner.isEmpty()) {
            return false;
        }
        for (int i = 0; i < inner.length(); i++) {
            char c = inner.charAt(i);
            if (!Character.isDigit(c)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 解析数组下标。
     * 输入必须先通过 isArrayIndex 判断。
     */
    public static int parseArrayIndex(String segment) {
        String inner = segment.substring(1, segment.length() - 1);
        return Integer.parseInt(inner);
    }

    /**
     * 编码数组下标为路径段格式。
     */
    public static String encodeArrayIndex(int index) {
        if (index < 0) {
            throw new TreeTransformException("INVALID_ARRAY_INDEX",
                    "数组下标不能为负数: " + index);
        }
        return "[" + index + "]";
    }

    private static String escapeSegment(String segment) {
        if (segment == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if (c == TreeTransformConfig.ESCAPE_CHAR) {
                sb.append(TreeTransformConfig.ESCAPE_CHAR);
                sb.append(TreeTransformConfig.ESCAPE_CHAR);
            } else if (c == TreeTransformConfig.SEPARATOR_CHAR) {
                sb.append(TreeTransformConfig.ESCAPE_CHAR);
                sb.append(TreeTransformConfig.SEPARATOR_CHAR);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
