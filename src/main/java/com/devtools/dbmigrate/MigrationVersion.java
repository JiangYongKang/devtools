package com.devtools.dbmigrate;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class MigrationVersion implements Comparable<MigrationVersion> {

    private final String original;
    private final List<Integer> segments;

    private MigrationVersion(String original, List<Integer> segments) {
        this.original = original;
        this.segments = List.copyOf(segments);
    }

    /**
     * 解析版本字符串为可比较的版本对象。
     * 版本比较全序假设：版本号由多个非负整数段组成，按段从左到右逐段比较；段数不足时以零补全后比较。
     * 非法版本字符串不会静默当作零版本通过，而是抛出异常。
     * 本方法无状态，线程安全；最坏情况复杂度 O(k)，k 为版本字符串长度。
     */
    public static MigrationVersion parse(String versionStr) {
        if (versionStr == null) {
            throw new DbMigrateException("NULL_INPUT", "版本字符串不能为空");
        }
        if (versionStr.isBlank()) {
            throw new DbMigrateException("INVALID_VERSION", "版本字符串不能为空");
        }

        String[] parts = versionStr.split("\\.");
        if (parts.length == 0) {
            throw new DbMigrateException("INVALID_VERSION", "版本字符串格式无效: " + versionStr);
        }

        List<Integer> segments = new ArrayList<>(parts.length);
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                throw new DbMigrateException("INVALID_VERSION", "版本段不能为空: " + versionStr);
            }
            if (trimmed.length() > 1 && trimmed.startsWith("0")) {
                throw new DbMigrateException("INVALID_VERSION", "版本段不能有前导零: " + versionStr);
            }
            try {
                long value = Long.parseLong(trimmed);
                if (value < 0) {
                    throw new DbMigrateException("INVALID_VERSION", "版本段不能为负数: " + versionStr);
                }
                if (value > Integer.MAX_VALUE) {
                    throw new DbMigrateException("INVALID_VERSION", "版本段超出范围: " + versionStr);
                }
                segments.add((int) value);
            } catch (NumberFormatException e) {
                throw new DbMigrateException("INVALID_VERSION", "版本段必须为非负整数: " + versionStr, e);
            }
        }

        return new MigrationVersion(versionStr, segments);
    }

    /**
     * 比较两个版本的顺序。
     * 版本比较全序假设：按段从左到右逐段比较；段数不足时以零补全后比较；相等版本返回 0。
     * 本方法无状态，线程安全；最坏情况复杂度 O(n)，n 为两个版本中较长的段数。
     */
    @Override
    public int compareTo(MigrationVersion other) {
        int maxLen = Math.max(this.segments.size(), other.segments.size());
        for (int i = 0; i < maxLen; i++) {
            int a = i < this.segments.size() ? this.segments.get(i) : 0;
            int b = i < other.segments.size() ? other.segments.get(i) : 0;
            if (a != b) {
                return Integer.compare(a, b);
            }
        }
        return 0;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MigrationVersion that)) return false;
        return this.compareTo(that) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(segments);
    }

    @Override
    public String toString() {
        return original;
    }

    public String original() {
        return original;
    }

    public String getOriginal() {
        return original;
    }

    public List<Integer> segments() {
        return segments;
    }

    public List<Integer> getSegments() {
        return segments;
    }

    public int segmentCount() {
        return segments.size();
    }

    public int getSegmentCount() {
        return segments.size();
    }
}
