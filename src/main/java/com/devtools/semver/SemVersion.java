package com.devtools.semver;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class SemVersion implements Comparable<SemVersion> {

    private final String original;
    private final long major;
    private final long minor;
    private final long patch;
    private final List<String> preRelease;
    private final String buildMetadata;
    private final boolean hasBuildMetadata;

    private SemVersion(String original, long major, long minor, long patch,
                       List<String> preRelease, String buildMetadata, boolean hasBuildMetadata) {
        this.original = original;
        this.major = major;
        this.minor = minor;
        this.patch = patch;
        this.preRelease = preRelease;
        this.buildMetadata = buildMetadata;
        this.hasBuildMetadata = hasBuildMetadata;
    }

    public String original() {
        return original;
    }

    public long major() {
        return major;
    }

    public long minor() {
        return minor;
    }

    public long patch() {
        return patch;
    }

    public List<String> preRelease() {
        return preRelease;
    }

    public String buildMetadata() {
        return buildMetadata;
    }

    public boolean hasBuildMetadata() {
        return hasBuildMetadata;
    }

    public boolean isPreRelease() {
        return !preRelease.isEmpty();
    }

    /**
     * 解析版本字符串为 SemVersion 对象。
     * 先行版语法切片：允许以 [-] 开头，段间用点分隔，每段为纯数字或字母数字混合（数字段不允许前导零）。
     * 构建元数据语法切片：允许以 [+] 开头，段间用点分隔，不参与版本优先级比较。
     * 本方法无状态，线程安全；最坏情况复杂度 O(n)，n 为版本字符串长度。
     */
    public static SemVersion parse(String versionStr, int maxLength) {
        if (versionStr == null) {
            throw new SemVerException("NULL_VERSION", "Version string cannot be null");
        }

        String trimmed = versionStr.trim();
        if (trimmed.isEmpty()) {
            throw new SemVerException("EMPTY_VERSION", "Version string cannot be empty");
        }

        if (trimmed.length() > maxLength) {
            throw new SemVerException("VERSION_TOO_LONG",
                    "Version length exceeds limit: " + trimmed.length() + " > " + maxLength);
        }

        int buildIndex = trimmed.indexOf('+');
        int preIndex = trimmed.indexOf('-');

        String corePart;
        String preReleasePart = null;
        String buildPart = null;
        boolean hasBuild = false;

        if (buildIndex >= 0) {
            if (preIndex >= 0 && preIndex < buildIndex) {
                corePart = trimmed.substring(0, preIndex);
                preReleasePart = trimmed.substring(preIndex + 1, buildIndex);
            } else {
                corePart = trimmed.substring(0, buildIndex);
            }
            buildPart = trimmed.substring(buildIndex + 1);
            hasBuild = true;
        } else {
            if (preIndex >= 0) {
                corePart = trimmed.substring(0, preIndex);
                preReleasePart = trimmed.substring(preIndex + 1);
            } else {
                corePart = trimmed;
            }
        }

        String[] coreParts = corePart.split("\\.");
        if (coreParts.length != 3) {
            throw new SemVerException("INVALID_CORE_VERSION",
                    "Core version must have exactly 3 segments: " + truncate(corePart, 30));
        }

        long major = parseNumericSegment(coreParts[0], "major");
        long minor = parseNumericSegment(coreParts[1], "minor");
        long patch = parseNumericSegment(coreParts[2], "patch");

        List<String> preReleaseList = new ArrayList<>();
        if (preReleasePart != null) {
            if (preReleasePart.isEmpty()) {
                throw new SemVerException("INVALID_PRERELEASE", "Pre-release cannot be empty");
            }
            String[] preParts = preReleasePart.split("\\.");
            for (String part : preParts) {
                validatePreReleaseSegment(part);
                preReleaseList.add(part);
            }
        }

        if (buildPart != null) {
            if (buildPart.isEmpty()) {
                throw new SemVerException("INVALID_BUILD_METADATA", "Build metadata cannot be empty");
            }
            String[] buildParts = buildPart.split("\\.");
            for (String part : buildParts) {
                validateBuildMetadataSegment(part);
            }
        }

        return new SemVersion(trimmed, major, minor, patch, preReleaseList, buildPart, hasBuild);
    }

    private static long parseNumericSegment(String segment, String name) {
        if (segment.isEmpty()) {
            throw new SemVerException("INVALID_CORE_VERSION", name + " segment cannot be empty");
        }
        if (segment.length() > 1 && segment.charAt(0) == '0') {
            throw new SemVerException("INVALID_CORE_VERSION",
                    name + " segment has leading zero: " + segment);
        }
        if (!isAllDigits(segment)) {
            throw new SemVerException("INVALID_CORE_VERSION",
                    name + " segment must be numeric: " + segment);
        }
        try {
            if (segment.length() > 18) {
                BigInteger bi = new BigInteger(segment);
                if (bi.compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0) {
                    throw new SemVerException("VERSION_NUMBER_TOO_LARGE",
                            name + " segment exceeds maximum value");
                }
                return bi.longValue();
            }
            return Long.parseLong(segment);
        } catch (NumberFormatException e) {
            throw new SemVerException("VERSION_NUMBER_TOO_LARGE",
                    name + " segment exceeds maximum value", e);
        }
    }

    private static boolean isAllDigits(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static void validatePreReleaseSegment(String segment) {
        if (segment.isEmpty()) {
            throw new SemVerException("INVALID_PRERELEASE", "Pre-release segment cannot be empty");
        }
        boolean allDigits = true;
        for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if (isInvalidIdentifierChar(c)) {
                throw new SemVerException("INVALID_PRERELEASE",
                        "Invalid character in pre-release segment: " + segment);
            }
            if (!Character.isDigit(c)) {
                allDigits = false;
            }
        }
        if (allDigits && segment.length() > 1 && segment.charAt(0) == '0') {
            throw new SemVerException("INVALID_PRERELEASE",
                    "Numeric pre-release segment has leading zero: " + segment);
        }
    }

    private static void validateBuildMetadataSegment(String segment) {
        if (segment.isEmpty()) {
            throw new SemVerException("INVALID_BUILD_METADATA",
                    "Build metadata segment cannot be empty");
        }
        for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if (isInvalidIdentifierChar(c)) {
                throw new SemVerException("INVALID_BUILD_METADATA",
                        "Invalid character in build metadata: " + segment);
            }
        }
    }

    private static boolean isInvalidIdentifierChar(char c) {
        return !((c >= '0' && c <= '9') ||
               (c >= 'a' && c <= 'z') ||
               (c >= 'A' && c <= 'Z') ||
               c == '-');
    }

    private static String truncate(String s, int max) {
        if (s.length() <= max) return s;
        return s.substring(0, max) + "...";
    }

    /**
     * 比较两个语义化版本的优先级。
     * 先行版顺序：发布版 > 先行版；先行版段按字典序与数字序混合比较。
     * 并列时稳定键：major > minor > patch > 先行版列表；构建元数据不参与比较。
     * 本方法无状态，线程安全；最坏情况复杂度 O(m)，m 为先行版段数。
     */
    @Override
    public int compareTo(SemVersion other) {
        if (this.major != other.major) {
            return Long.compare(this.major, other.major);
        }
        if (this.minor != other.minor) {
            return Long.compare(this.minor, other.minor);
        }
        if (this.patch != other.patch) {
            return Long.compare(this.patch, other.patch);
        }

        boolean thisPre = !this.preRelease.isEmpty();
        boolean otherPre = !other.preRelease.isEmpty();
        if (thisPre != otherPre) {
            return thisPre ? -1 : 1;
        }

        if (thisPre) {
            return comparePreRelease(this.preRelease, other.preRelease);
        }

        return 0;
    }

    private int comparePreRelease(List<String> a, List<String> b) {
        int minLen = Math.min(a.size(), b.size());
        for (int i = 0; i < minLen; i++) {
            int cmp = comparePreReleaseSegment(a.get(i), b.get(i));
            if (cmp != 0) return cmp;
        }
        return Integer.compare(a.size(), b.size());
    }

    private int comparePreReleaseSegment(String a, String b) {
        boolean aNumeric = isAllDigits(a);
        boolean bNumeric = isAllDigits(b);

        if (aNumeric && bNumeric) {
            if (a.length() > 18 || b.length() > 18) {
                BigInteger ai = new BigInteger(a);
                BigInteger bi = new BigInteger(b);
                return ai.compareTo(bi);
            }
            return Long.compare(Long.parseLong(a), Long.parseLong(b));
        }

        if (aNumeric != bNumeric) {
            return aNumeric ? -1 : 1;
        }

        return a.compareTo(b);
    }

    /**
     * 判断两个版本是否相等（按语义化版本规范）。
     * 相等定义：major、minor、patch 完全相同，先行版列表完全相同；构建元数据不参与相等判定。
     * 本方法无状态，线程安全；最坏情况复杂度 O(m)，m 为先行版段数。
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SemVersion that = (SemVersion) o;
        return major == that.major &&
               minor == that.minor &&
               patch == that.patch &&
               preRelease.equals(that.preRelease);
    }

    @Override
    public int hashCode() {
        return Objects.hash(major, minor, patch, preRelease);
    }

    /**
     * 判断是否与另一个版本兼容（同一大版本下，后发布的版本兼容先发布的版本）。
     * 兼容定义：major 相同，且 this 的优先级 >= other 的优先级。
     * 本方法无状态，线程安全；复杂度同 compareTo。
     */
    public boolean isCompatibleWith(SemVersion other) {
        if (this.major != other.major) {
            return false;
        }
        return this.compareTo(other) >= 0;
    }

    @Override
    public String toString() {
        return original;
    }
}
