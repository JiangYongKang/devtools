package com.devtools.nestedpath;

import java.util.ArrayList;
import java.util.List;

public class PathParser {

    public static final String VERSION = "1.0.0";
    public static final int MAX_PATH_DEPTH = 32;
    public static final int MAX_PATH_LENGTH = 8192;

    /**
     * 字段覆盖顺序：按字符串顺序解析，先处理引号键名再处理数组下标。
     * 拷贝深度：路径解析过程无对象拷贝，只生成不可变的路径段列表。
     * 共享引用风险：返回的 List 是新创建的，但 String 元素是字符串常量池共享，无写入风险。
     * 最坏情况路径解析时间上界：O(n) 扫描 + O(d) 深度验证，n=路径字符数，d=深度（<=32）。
     * 路径语法版本：与 VERSION=1.0.0 对齐，支持点分隔、方括号数组下标、双引号转义键名。
     */
    public List<PathSegment> parse(String path) {
        if (path == null || path.isBlank()) {
            throw new NestedPathException(
                    NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                    "Path cannot be null or blank",
                    path
            );
        }
        if (path.length() > MAX_PATH_LENGTH) {
            throw new NestedPathException(
                    NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                    "Path length exceeds limit: " + path.length() + " > " + MAX_PATH_LENGTH,
                    path
            );
        }
        if (path.startsWith(".") || path.endsWith(".")) {
            throw new NestedPathException(
                    NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                    "Path cannot start or end with '.'",
                    path
            );
        }

        List<PathSegment> segments = new ArrayList<>();
        char[] chars = path.toCharArray();
        int i = 0;

        while (i < chars.length) {
            if (chars[i] == '"') {
                i++;
                StringBuilder sb = new StringBuilder();
                boolean escaped = false;
                boolean closed = false;
                while (i < chars.length) {
                    if (escaped) {
                        sb.append(chars[i]);
                        escaped = false;
                        i++;
                    } else if (chars[i] == '\\') {
                        escaped = true;
                        i++;
                    } else if (chars[i] == '"') {
                        closed = true;
                        i++;
                        break;
                    } else {
                        sb.append(chars[i]);
                        i++;
                    }
                }
                if (!closed) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Unclosed quoted key",
                            path,
                            i
                    );
                }
                if (escaped) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Dangling escape character",
                            path,
                            i
                    );
                }
                segments.add(new PathSegment.Key(sb.toString()));
                if (i < chars.length && chars[i] != '.' && chars[i] != '[') {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Expected '.' or '[' after quoted key",
                            path,
                            i
                    );
                }
            } else if (chars[i] == '[') {
                i++;
                if (i >= chars.length) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Unclosed array index",
                            path,
                            i - 1
                    );
                }
                StringBuilder sb = new StringBuilder();
                boolean closed = false;
                while (i < chars.length) {
                    if (chars[i] == ']') {
                        closed = true;
                        i++;
                        break;
                    }
                    if (!Character.isDigit(chars[i]) && !(sb.isEmpty() && chars[i] == '-')) {
                        throw new NestedPathException(
                                NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                                "Invalid array index character: " + chars[i],
                                path,
                                i
                        );
                    }
                    sb.append(chars[i]);
                    i++;
                }
                if (!closed) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Unclosed array index",
                            path,
                            i
                    );
                }
                if (sb.isEmpty()) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Empty array index",
                            path,
                            i
                    );
                }
                try {
                    int index = Integer.parseInt(sb.toString());
                    if (index < 0) {
                        throw new NestedPathException(
                                NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                                "Negative array index: " + index,
                                path
                        );
                    }
                    segments.add(new PathSegment.Index(index));
                } catch (NumberFormatException e) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Invalid array index: " + sb,
                            path
                    );
                }
                if (i < chars.length && chars[i] != '.' && chars[i] != '[') {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Expected '.' or '[' after array index",
                            path,
                            i
                    );
                }
            } else if (chars[i] == '.') {
                if (segments.isEmpty()) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Unexpected '.' at start",
                            path,
                            i
                    );
                }
                i++;
                if (i >= chars.length) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Unexpected '.' at end",
                            path,
                            i
                    );
                }
                if (chars[i] == '.' || chars[i] == ']') {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Unexpected sequence after '.'",
                            path,
                            i
                    );
                }
            } else {
                StringBuilder sb = new StringBuilder();
                while (i < chars.length && chars[i] != '.' && chars[i] != '[' && chars[i] != ']') {
                    sb.append(chars[i]);
                    i++;
                }
                String key = sb.toString();
                if (key.isEmpty()) {
                    throw new NestedPathException(
                            NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                            "Empty key",
                            path,
                            i
                    );
                }
                segments.add(new PathSegment.Key(key));
            }
        }

        if (segments.isEmpty()) {
            throw new NestedPathException(
                    NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                    "Empty path segments",
                    path
            );
        }

        if (segments.size() > MAX_PATH_DEPTH) {
            throw new NestedPathException(
                    NestedPathErrorCodes.PATH_DEPTH_EXCEEDED,
                    "Path depth exceeds limit: " + segments.size() + " > " + MAX_PATH_DEPTH,
                    path
            );
        }

        return List.copyOf(segments);
    }

    /**
     * 字段覆盖顺序：按路径段顺序重建字符串。
     * 拷贝深度：无对象拷贝，仅字符串拼接。
     * 共享引用风险：无共享可变引用。
     * 最坏情况时间上界：O(d) 拼接，d=路径段数（<=32）。
     */
    public String reconstruct(List<PathSegment> segments) {
        if (segments == null || segments.isEmpty()) {
            throw new NestedPathException(
                    NestedPathErrorCodes.INVALID_PATH_SYNTAX,
                    "Cannot reconstruct from empty segments"
            );
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segments.size(); i++) {
            PathSegment seg = segments.get(i);
            if (seg instanceof PathSegment.Key keySeg) {
                String key = keySeg.name();
                if (i > 0) {
                    sb.append('.');
                }
                if (needsQuoting(key)) {
                    sb.append(quoteAndEscape(key));
                } else {
                    sb.append(key);
                }
            } else if (seg instanceof PathSegment.Index indexSeg) {
                sb.append('[').append(indexSeg.value()).append(']');
            }
        }
        return sb.toString();
    }

    private boolean needsQuoting(String key) {
        if (key.isEmpty()) return true;
        for (char c : key.toCharArray()) {
            if (c == '.' || c == '[' || c == ']' || c == '"' || c == '\\') {
                return true;
            }
            if (!Character.isLetterOrDigit(c) && c != '_' && c != '-' && c != '$') {
                return true;
            }
        }
        return false;
    }

    private String quoteAndEscape(String key) {
        StringBuilder sb = new StringBuilder();
        sb.append('"');
        for (char c : key.toCharArray()) {
            if (c == '"') {
                sb.append("\\\"");
            } else if (c == '\\') {
                sb.append("\\\\");
            } else {
                sb.append(c);
            }
        }
        sb.append('"');
        return sb.toString();
    }
}
