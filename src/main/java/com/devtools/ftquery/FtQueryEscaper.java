package com.devtools.ftquery;

import java.text.Normalizer;

/**
 * 字符串转义器。
 * 线程安全：无状态服务，线程安全。
 * 转义约束：应用 Unicode 规范化（NFC），然后转义特殊字符。
 */
public final class FtQueryEscaper {

    private FtQueryEscaper() {}

    /**
     * 转义字符串值（用于引号包裹的字符串）。
     * 转义完备性假设：先进行 Unicode NFC 规范化，然后转义反斜杠、引号等特殊字符。
     * 拒绝策略：无（转义后仍合法）。
     * 最坏情况树遍历节点数上界：O(N)，N 为字符串长度。
     *
     * @param value 原始字符串
     * @return 转义后的字符串
     */
    public static String escapeString(String value) {
        if (value == null) {
            return "null";
        }

        String normalized = Normalizer.normalize(value, Normalizer.Form.NFC);

        StringBuilder sb = new StringBuilder(normalized.length() * 2);
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            switch (c) {
                case '\\':
                    sb.append("\\\\");
                    break;
                case '"':
                    sb.append("\\\"");
                    break;
                case '\'':
                    sb.append("\\'");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                case '\0':
                    sb.append("\\0");
                    break;
                case '*':
                    sb.append("\\*");
                    break;
                case '?':
                    sb.append("\\?");
                    break;
                case '[':
                    sb.append("\\[");
                    break;
                case ']':
                    sb.append("\\]");
                    break;
                case '(':
                    sb.append("\\(");
                    break;
                case ')':
                    sb.append("\\)");
                    break;
                case '{':
                    sb.append("\\{");
                    break;
                case '}':
                    sb.append("\\}");
                    break;
                default:
                    if (Character.isISOControl(c)) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    /**
     * 转义字段名（防止注入）。
     * 转义完备性假设：仅允许 ASCII 字母、数字和下划线，其他字符被拒绝。
     * 拒绝策略：包含非法字符时抛出异常。
     * 最坏情况树遍历节点数上界：O(N)，N 为字段名长度。
     *
     * @param field 字段名
     * @return 规范化后的字段名（小写）
     * @throws FtQueryException 包含非法字符
     */
    public static String escapeFieldName(String field) {
        if (field == null) {
            throw new FtQueryException("NULL_FIELD", "Field name cannot be null");
        }

        String normalized = field.toLowerCase();

        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_')) {
                throw new FtQueryException("INVALID_FIELD_CHARS",
                        "Field name contains invalid characters: " + field);
            }
        }

        return normalized;
    }

    /**
     * 格式化日期字符串（ISO 格式）。
     * 转义完备性假设：日期字符串已在校验阶段验证格式。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param dateStr 日期字符串
     * @return 带引号的日期字符串
     */
    public static String formatDate(String dateStr) {
        if (dateStr == null) {
            return "null";
        }
        return "\"" + escapeString(dateStr) + "\"";
    }
}
