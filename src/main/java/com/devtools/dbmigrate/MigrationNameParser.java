package com.devtools.dbmigrate;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MigrationNameParser {

    private static final String VERSION_GROUP = "version";
    private static final String DESCRIPTION_GROUP = "description";
    private static final String EXTENSION_GROUP = "extension";
    private static final Pattern NAME_PATTERN = Pattern.compile(
            "^V(?<" + VERSION_GROUP + ">\\d+(?:\\.\\d+)*)__(?<" + DESCRIPTION_GROUP + ">[^/\\\\]+)\\.(?<" + EXTENSION_GROUP + ">[a-zA-Z0-9]+)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final int DEFAULT_MAX_PATH_DEPTH = 3;
    private static final int DEFAULT_MAX_BATCH_SIZE = 100;
    private static final List<String> DEFAULT_ALLOWED_EXTENSIONS = Collections.singletonList("sql");
    private static final String FORBIDDEN_PATH_CHARS = "\u0000";
    private static final String PATH_SEPARATOR = "/";
    private static final String PARENT_DIR = "..";
    private static final String CURRENT_DIR = ".";

    private MigrationNameParser() {
    }

    /**
     * 解析迁移脚本文件名。
     * 版本比较全序假设：版本号由多个非负整数段组成，按段从左到右逐段比较；段数不足时以零补全后比较。
     * 路径深度检查：脚本路径相对于仓库根的目录层级有上界约束，用于防止深层目录导致的路径搜索性能问题。
     * 大小写敏感策略：文件名比较时大小写敏感，V1 和 v1 视为不同版本；扩展名比较时大小写不敏感。
     * 本方法无状态，线程安全；最坏情况复杂度 O(k)，k 为文件路径字符串长度。
     */
    public static ParsedMigration parse(String relativePath, MigrationNamingTemplate template) {
        if (relativePath == null) {
            throw new DbMigrateException("NULL_INPUT", "relativePath 不能为空");
        }
        if (relativePath.isBlank()) {
            throw new DbMigrateException("INVALID_PATH", "relativePath 不能为空字符串");
        }
        if (relativePath.contains(FORBIDDEN_PATH_CHARS)) {
            throw new DbMigrateException("INVALID_PATH", "路径包含非法字符: " + relativePath);
        }

        String normalized = normalizePath(relativePath);
        validateNoTraversal(normalized);

        int depth = getPathDepth(normalized);
        if (depth > template.maxPathDepth()) {
            throw new DbMigrateException("PATH_DEPTH_EXCEEDED",
                    "路径深度超过上限: " + depth + " > " + template.maxPathDepth() + ", 路径: " + normalized);
        }

        String fileName = getFileName(normalized);
        Matcher matcher = NAME_PATTERN.matcher(fileName);
        if (!matcher.matches()) {
            throw new DbMigrateException("INVALID_NAME_TEMPLATE",
                    "文件名不符合命名模板: " + fileName +
                            " (期望格式: V{版本号}__{描述}.sql, 如 V1.0.0__init.sql)");
        }

        String versionStr = matcher.group(VERSION_GROUP);
        String description = matcher.group(DESCRIPTION_GROUP);
        String extension = matcher.group(EXTENSION_GROUP);

        if (!template.allowedExtensions().stream()
                .anyMatch(e -> e.equalsIgnoreCase(extension))) {
            throw new DbMigrateException("INVALID_EXTENSION",
                    "扩展名不在允许列表中: " + extension +
                            ", 允许: " + template.allowedExtensions());
        }

        MigrationVersion version = MigrationVersion.parse(versionStr);
        return new ParsedMigration(normalized, version, description, extension);
    }

    private static String normalizePath(String path) {
        String p = path.replace("\\", "/");
        while (p.contains("//")) {
            p = p.replace("//", "/");
        }
        if (p.startsWith("/")) {
            throw new DbMigrateException("INVALID_PATH", "路径不能以 / 开头: " + path);
        }
        return p;
    }

    private static void validateNoTraversal(String normalized) {
        String[] parts = normalized.split("/");
        for (String part : parts) {
            if (PARENT_DIR.equals(part)) {
                throw new DbMigrateException("PATH_TRAVERSAL_DETECTED",
                        "检测到路径穿越攻击: " + normalized);
            }
        }
    }

    private static int getPathDepth(String normalized) {
        if (normalized.isEmpty()) return 0;
        String[] parts = normalized.split("/");
        int depth = 0;
        for (String part : parts) {
            if (!part.isEmpty() && !CURRENT_DIR.equals(part)) {
                depth++;
            }
        }
        return Math.max(0, depth - 1);
    }

    private static String getFileName(String normalized) {
        int lastSlash = normalized.lastIndexOf('/');
        if (lastSlash < 0) {
            return normalized;
        }
        return normalized.substring(lastSlash + 1);
    }

    public static int getDefaultMaxPathDepth() {
        return DEFAULT_MAX_PATH_DEPTH;
    }

    public static int getDefaultMaxBatchSize() {
        return DEFAULT_MAX_BATCH_SIZE;
    }

    public static List<String> getDefaultAllowedExtensions() {
        return DEFAULT_ALLOWED_EXTENSIONS;
    }

    public static MigrationNamingTemplate defaultTemplate() {
        return new MigrationNamingTemplate(
                DEFAULT_MAX_PATH_DEPTH,
                DEFAULT_MAX_BATCH_SIZE,
                DEFAULT_ALLOWED_EXTENSIONS
        );
    }
}
