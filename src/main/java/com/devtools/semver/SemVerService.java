package com.devtools.semver;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class SemVerService {

    private static final int DEFAULT_MAX_VERSION_LENGTH = 256;
    private static final int DEFAULT_MAX_VERSION_COUNT = 500;
    private static final int MAX_BATCH_PRODUCT = 100000;

    /**
     * 比较两个语义化版本。
     * 先行版顺序：发布版大于先行版；先行版段按数字序与字典序混合比较。
     * 比较结果：负数表示左版本较小，正数表示左版本较大，0 表示相等。
     * 本方法无状态，线程安全；最坏情况复杂度 O(n)，n 为版本字符串长度。
     */
    public SemVerCompareResult compare(SemVerCompareRequest request) {
        int maxLen = resolveMaxLength(request.maxVersionLength());

        if (request.leftVersion() == null || request.rightVersion() == null) {
            throw new SemVerException("NULL_INPUT", "Both leftVersion and rightVersion must be provided");
        }

        SemVersion left = SemVersion.parse(request.leftVersion(), maxLen);
        SemVersion right = SemVersion.parse(request.rightVersion(), maxLen);

        int cmp = left.compareTo(right);
        boolean equal = left.equals(right);
        boolean compatible = left.isCompatibleWith(right);

        return new SemVerCompareResult(
                left.original(),
                right.original(),
                cmp,
                equal,
                compatible,
                null,
                null,
                0,
                0,
                null
        );
    }

    /**
     * 对版本列表进行稳定排序。
     * 先行版排序：发布版排在先行版之后（升序时）；并列时保持输入相对顺序（稳定排序）。
     * 排序键契约：默认仅比较优先级，构建元数据不参与；可通过 includeBuildMetadata 启用。
     * 批量排序为非原地修改，返回新的排序列表；本方法无状态，线程安全。
     * 最坏情况复杂度：排序 O(n log n)，解析 O(k * n)，k 为单版本平均长度，n 为版本数量。
     */
    public SemVerCompareResult sort(SemVerCompareRequest request) {
        int maxLen = resolveMaxLength(request.maxVersionLength());

        if (request.versions() == null) {
            throw new SemVerException("NULL_INPUT", "Versions list cannot be null");
        }

        List<String> originalList = request.versions();
        int count = originalList.size();

        if (count > DEFAULT_MAX_VERSION_COUNT) {
            throw new SemVerException("TOO_MANY_VERSIONS",
                    "Version count exceeds limit: " + count + " > " + DEFAULT_MAX_VERSION_COUNT);
        }

        int totalLength = 0;
        for (String v : originalList) {
            if (v != null) {
                totalLength += v.length();
            }
        }
        if (totalLength > MAX_BATCH_PRODUCT) {
            throw new SemVerException("BATCH_PRODUCT_EXCEEDED",
                    "Total version length exceeds batch limit: " + totalLength + " > " + MAX_BATCH_PRODUCT);
        }

        boolean ascending = request.ascending() == null || request.ascending();
        boolean includeBuild = request.includeBuildMetadata() != null && request.includeBuildMetadata();

        List<IndexedVersion> indexed = new ArrayList<>(count);
        List<SemVerCompareResult.InvalidVersion> invalidVersions = new ArrayList<>();
        List<SemVerCompareResult.VersionParseInfo> parsedVersions = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            String v = originalList.get(i);
            try {
                SemVersion sv = SemVersion.parse(v, maxLen);
                indexed.add(new IndexedVersion(i, sv));
                parsedVersions.add(new SemVerCompareResult.VersionParseInfo(
                        i,
                        sv.original(),
                        sv.major(),
                        sv.minor(),
                        sv.patch(),
                        sv.isPreRelease(),
                        sv.preRelease(),
                        sv.buildMetadata(),
                        sv.hasBuildMetadata()
                ));
            } catch (SemVerException e) {
                invalidVersions.add(new SemVerCompareResult.InvalidVersion(
                        i,
                        v,
                        e.getErrorCode(),
                        e.getMessage()
                ));
            }
        }

        Comparator<IndexedVersion> comparator = (a, b) -> {
            int cmp = a.version.compareTo(b.version);
            if (cmp == 0 && includeBuild) {
                cmp = compareBuildMetadata(a.version, b.version);
            }
            if (cmp == 0) {
                cmp = Integer.compare(a.index, b.index);
            }
            return cmp;
        };

        if (!ascending) {
            comparator = comparator.reversed();
        }

        indexed.sort(comparator);

        List<String> sorted = new ArrayList<>(indexed.size());
        for (IndexedVersion iv : indexed) {
            sorted.add(iv.version.original());
        }

        return new SemVerCompareResult(
                null,
                null,
                null,
                false,
                false,
                sorted,
                parsedVersions,
                indexed.size(),
                invalidVersions.size(),
                invalidVersions
        );
    }

    private int compareBuildMetadata(SemVersion a, SemVersion b) {
        String bmA = a.buildMetadata();
        String bmB = b.buildMetadata();

        if (bmA == null && bmB == null) return 0;
        if (bmA == null) return -1;
        if (bmB == null) return 1;

        String[] partsA = bmA.split("\\.");
        String[] partsB = bmB.split("\\.");

        int minLen = Math.min(partsA.length, partsB.length);
        for (int i = 0; i < minLen; i++) {
            int cmp = compareBuildSegment(partsA[i], partsB[i]);
            if (cmp != 0) return cmp;
        }
        return Integer.compare(partsA.length, partsB.length);
    }

    private int compareBuildSegment(String a, String b) {
        boolean aNumeric = isAllDigits(a);
        boolean bNumeric = isAllDigits(b);

        if (aNumeric && bNumeric) {
            return Long.compare(Long.parseLong(a), Long.parseLong(b));
        }

        if (aNumeric != bNumeric) {
            return aNumeric ? -1 : 1;
        }

        return a.compareTo(b);
    }

    private boolean isAllDigits(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private int resolveMaxLength(Integer requested) {
        if (requested == null) {
            return DEFAULT_MAX_VERSION_LENGTH;
        }
        if (requested < 5) {
            throw new SemVerException("INVALID_PARAMETER",
                    "maxVersionLength must be at least 5");
        }
        return Math.min(requested, DEFAULT_MAX_VERSION_LENGTH);
    }

    public static int getDefaultMaxVersionLength() {
        return DEFAULT_MAX_VERSION_LENGTH;
    }

    public static int getDefaultMaxVersionCount() {
        return DEFAULT_MAX_VERSION_COUNT;
    }

    public static int getMaxBatchProduct() {
        return MAX_BATCH_PRODUCT;
    }

    private record IndexedVersion(int index, SemVersion version) {
    }
}
