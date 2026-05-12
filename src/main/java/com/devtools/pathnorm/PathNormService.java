package com.devtools.pathnorm;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

@Service
public class PathNormService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_NULL_PATH = "NULL_PATH";
    private static final String ERROR_CODE_EMPTY_PATH = "EMPTY_PATH";
    private static final String ERROR_CODE_PATH_TOO_LONG = "PATH_TOO_LONG";
    private static final String ERROR_CODE_DEPTH_TOO_LARGE = "DEPTH_TOO_LARGE";
    private static final String ERROR_CODE_RESERVED_NAME = "RESERVED_NAME";
    private static final String ERROR_CODE_INVALID_PLATFORM = "INVALID_PLATFORM";

    private static final int MAX_PATH_BYTES = 4096;
    private static final int MAX_SEGMENT_DEPTH = 256;

    private static final Set<String> WINDOWS_RESERVED_NAMES = Set.of(
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    );

    private static final String WINDOWS_SEPARATOR = "\\";
    private static final String POSIX_SEPARATOR = "/";

    /**
     * 规范化单个路径。
     * 盘符归一：Windows 平台下，若未设置 preserveDriveCase=true，则将盘符字母转换为大写（如 "c:" → "C:"）。
     * 双分隔符折叠：将连续的多个分隔符（如 "//" 或 "\\\\"）折叠为单个分隔符，但 UNC 前缀（"\\\\" 或 "//"）保留。
     * 最坏情况段数线性上界：O(N) 其中 N 为路径字符数，段数最多为 N/2 + 1，受 MAX_SEGMENT_DEPTH 限制。
     * 线程安全：无状态服务，线程安全。
     * 是否分配归一缓冲：使用 StringBuilder 动态构建结果，避免多次字符串拼接分配。
     */
    public PathNormResult normalize(PathNormRequest request) {
        if (request == null) {
            throw new PathNormException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.path() == null) {
            throw new PathNormException(ERROR_CODE_NULL_PATH, "Path cannot be null", "path");
        }

        String originalPath = request.path();
        if (originalPath.isEmpty()) {
            throw new PathNormException(ERROR_CODE_EMPTY_PATH, "Path cannot be empty", "path");
        }

        PathNormPlatform platform = request.platform() != null ? request.platform() : PathNormPlatform.NEUTRAL;
        boolean resolveParentReferences = Boolean.TRUE.equals(request.resolveParentReferences());
        boolean preserveDriveCase = Boolean.TRUE.equals(request.preserveDriveCase());
        boolean checkReservedNames = Boolean.TRUE.equals(request.checkReservedNames());

        int byteLength = originalPath.getBytes(StandardCharsets.UTF_8).length;
        if (byteLength > MAX_PATH_BYTES) {
            throw new PathNormException(ERROR_CODE_PATH_TOO_LONG,
                    "Path length (" + byteLength + " bytes) exceeds limit (" + MAX_PATH_BYTES + " bytes)", "path");
        }

        List<String> warnings = new ArrayList<>();
        boolean hasReservedName = false;
        boolean hasEmptySegment = false;
        boolean isRootEscape = false;

        String normalizedPath;
        String displayPath;

        switch (platform) {
            case WINDOWS:
                NormalizationResult winResult = normalizeWindowsPath(originalPath, resolveParentReferences, preserveDriveCase);
                normalizedPath = winResult.normalizedPath;
                displayPath = winResult.displayPath;
                hasEmptySegment = winResult.hasEmptySegment;
                isRootEscape = winResult.isRootEscape;

                if (checkReservedNames) {
                    List<String> segments = extractSegments(normalizedPath, WINDOWS_SEPARATOR);
                    for (String segment : segments) {
                        String upperSegment = segment.toUpperCase();
                        int dotIndex = upperSegment.indexOf('.');
                        String namePart = dotIndex >= 0 ? upperSegment.substring(0, dotIndex) : upperSegment;
                        if (WINDOWS_RESERVED_NAMES.contains(namePart)) {
                            hasReservedName = true;
                            warnings.add("Reserved Windows device name detected: " + segment);
                        }
                    }
                }
                break;

            case POSIX:
                NormalizationResult posixResult = normalizePosixPath(originalPath, resolveParentReferences);
                normalizedPath = posixResult.normalizedPath;
                displayPath = posixResult.displayPath;
                hasEmptySegment = posixResult.hasEmptySegment;
                isRootEscape = posixResult.isRootEscape;
                break;

            case NEUTRAL:
            default:
                NormalizationResult neutralResult = normalizeNeutralPath(originalPath, resolveParentReferences);
                normalizedPath = neutralResult.normalizedPath;
                displayPath = neutralResult.displayPath;
                hasEmptySegment = neutralResult.hasEmptySegment;
                isRootEscape = neutralResult.isRootEscape;
                break;
        }

        List<String> segments = extractSegments(normalizedPath, platform == PathNormPlatform.WINDOWS ? WINDOWS_SEPARATOR : POSIX_SEPARATOR);
        if (segments.size() > MAX_SEGMENT_DEPTH) {
            throw new PathNormException(ERROR_CODE_DEPTH_TOO_LARGE,
                    "Path depth (" + segments.size() + ") exceeds limit (" + MAX_SEGMENT_DEPTH + ")", "path");
        }

        if (isRootEscape) {
            warnings.add("Path traversal detected: path escapes root directory");
        }

        return new PathNormResult(
                originalPath,
                normalizedPath,
                displayPath,
                platform,
                hasReservedName,
                hasEmptySegment,
                isRootEscape,
                warnings.isEmpty() ? Collections.emptyList() : warnings
        );
    }

    /**
     * 规范化 Windows 路径。
     * 盘符归一：若未设置 preserveDriveCase=true，则将盘符字母转换为大写。
     * 双分隔符折叠：将连续的多个反斜杠折叠为单个，但 UNC 前缀保留。
     * 最坏情况段数线性上界：O(N) 其中 N 为路径字符数。
     * 线程安全：无状态方法，线程安全。
     * 是否分配归一缓冲：使用 StringBuilder 构建结果。
     */
    private NormalizationResult normalizeWindowsPath(String path, boolean resolveParentReferences, boolean preserveDriveCase) {
        boolean hasEmptySegment = false;
        boolean isRootEscape = false;
        StringBuilder sb = new StringBuilder(path.length());

        boolean isUnc = path.startsWith("\\\\") || path.startsWith("//");
        boolean hasDrive = false;
        int startIndex = 0;

        if (path.length() >= 2 && path.charAt(1) == ':') {
            hasDrive = true;
            char drive = path.charAt(0);
            if (!preserveDriveCase && Character.isLetter(drive)) {
                sb.append(Character.toUpperCase(drive));
            } else {
                sb.append(drive);
            }
            sb.append(':');
            startIndex = 2;
        } else if (isUnc) {
            sb.append("\\\\");
            startIndex = 2;
        }

        boolean hasTrailingSeparatorAfterDrive = false;
        if (hasDrive && startIndex < path.length() && isWindowsSeparator(path.charAt(startIndex))) {
            hasTrailingSeparatorAfterDrive = true;
            sb.append('\\');
            startIndex++;
        }

        boolean prevIsSeparator = false;

        for (int i = startIndex; i < path.length(); i++) {
            char c = path.charAt(i);
            boolean isSep = isWindowsSeparator(c);

            if (isSep) {
                if (!prevIsSeparator) {
                    sb.append('\\');
                    prevIsSeparator = true;
                } else {
                    hasEmptySegment = true;
                }
            } else {
                sb.append(c);
                prevIsSeparator = false;
            }
        }

        String folded = sb.toString();
        String pathWithoutPrefix;
        String prefix = "";

        if (isUnc) {
            prefix = "\\\\";
            pathWithoutPrefix = folded.length() > 2 ? folded.substring(2) : "";
        } else if (hasDrive) {
            int colonIndex = folded.indexOf(':');
            if (colonIndex >= 0 && colonIndex + 1 < folded.length() && folded.charAt(colonIndex + 1) == '\\') {
                prefix = folded.substring(0, colonIndex + 2);
                pathWithoutPrefix = folded.substring(colonIndex + 2);
            } else if (colonIndex >= 0) {
                prefix = folded.substring(0, colonIndex + 1);
                pathWithoutPrefix = folded.substring(colonIndex + 1);
            } else {
                prefix = "";
                pathWithoutPrefix = folded;
            }
        } else {
            boolean isAbsoluteRoot = path.length() > 0 && isWindowsSeparator(path.charAt(0));
            if (isAbsoluteRoot) {
                prefix = "\\";
                pathWithoutPrefix = folded.length() > 1 ? folded.substring(1) : "";
            } else {
                prefix = "";
                pathWithoutPrefix = folded;
            }
        }

        boolean isAbsolute = isUnc || hasDrive || (path.length() > 0 && isWindowsSeparator(path.charAt(0)));

        List<String> segments;
        if (pathWithoutPrefix.isEmpty()) {
            segments = Collections.emptyList();
        } else {
            String[] parts = pathWithoutPrefix.split("\\\\", -1);
            segments = Arrays.asList(parts);
        }

        List<String> resolvedSegments = new ArrayList<>();

        for (int i = 0; i < segments.size(); i++) {
            String seg = segments.get(i);
            if (seg.isEmpty()) {
                if (i > 0 && i < segments.size() - 1) {
                    hasEmptySegment = true;
                }
            } else if (seg.equals(".")) {
            } else if (seg.equals("..")) {
                if (resolveParentReferences) {
                    if (!resolvedSegments.isEmpty() && !resolvedSegments.get(resolvedSegments.size() - 1).equals("..")) {
                        resolvedSegments.remove(resolvedSegments.size() - 1);
                    } else if (!isAbsolute) {
                        resolvedSegments.add("..");
                    } else {
                        isRootEscape = true;
                    }
                } else {
                    resolvedSegments.add("..");
                }
            } else {
                resolvedSegments.add(seg);
            }
        }

        StringBuilder result = new StringBuilder();
        StringBuilder display = new StringBuilder();

        result.append(prefix);
        display.append(prefix);

        if (!resolvedSegments.isEmpty()) {
            result.append(String.join("\\", resolvedSegments));
            display.append(String.join("\\", resolvedSegments));
        }

        if (result.length() == 0) {
            result.append('\\');
            display.append('\\');
        } else if (hasDrive && result.length() == 2 && result.charAt(1) == ':') {
            result.append('\\');
            display.append('\\');
        }

        return new NormalizationResult(result.toString(), display.toString(), hasEmptySegment, isRootEscape);
    }

    /**
     * 规范化 POSIX 路径。
     * 盘符归一：POSIX 无盘符概念，不涉及。
     * 双分隔符折叠：将连续的多个斜杠折叠为单个。
     * 最坏情况段数线性上界：O(N) 其中 N 为路径字符数。
     * 线程安全：无状态方法，线程安全。
     * 是否分配归一缓冲：使用 StringBuilder 构建结果。
     */
    private NormalizationResult normalizePosixPath(String path, boolean resolveParentReferences) {
        boolean hasEmptySegment = false;
        boolean isRootEscape = false;
        StringBuilder sb = new StringBuilder(path.length());

        boolean isAbsolute = path.startsWith("/");
        boolean prevIsSeparator = false;

        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            boolean isSep = (c == '/');

            if (isSep) {
                if (!prevIsSeparator) {
                    sb.append('/');
                    prevIsSeparator = true;
                } else if (i > 0) {
                    hasEmptySegment = true;
                }
            } else {
                sb.append(c);
                prevIsSeparator = false;
            }
        }

        String folded = sb.toString();
        List<String> segments = extractSegments(folded, POSIX_SEPARATOR);
        List<String> resolvedSegments = new ArrayList<>();

        for (String seg : segments) {
            if (seg.isEmpty()) {
            } else if (seg.equals(".")) {
            } else if (seg.equals("..")) {
                if (resolveParentReferences) {
                    if (!resolvedSegments.isEmpty() && !resolvedSegments.get(resolvedSegments.size() - 1).equals("..")) {
                        resolvedSegments.remove(resolvedSegments.size() - 1);
                    } else if (!isAbsolute) {
                        resolvedSegments.add("..");
                    } else {
                        isRootEscape = true;
                    }
                } else {
                    resolvedSegments.add("..");
                }
            } else {
                resolvedSegments.add(seg);
            }
        }

        StringBuilder result = new StringBuilder();
        StringBuilder display = new StringBuilder();

        if (isAbsolute) {
            result.append('/');
            display.append('/');
        }

        if (!resolvedSegments.isEmpty()) {
            result.append(String.join("/", resolvedSegments));
            display.append(String.join("/", resolvedSegments));
        }

        if (result.length() == 0) {
            result.append('.');
            display.append('.');
        }

        return new NormalizationResult(result.toString(), display.toString(), hasEmptySegment, isRootEscape);
    }

    /**
     * 规范化中性路径。
     * 盘符归一：中性模式下保留盘符（若存在），不做大小写归一。
     * 双分隔符折叠：将连续的混合分隔符（/ 和 \）折叠为单个斜杠。
     * 最坏情况段数线性上界：O(N) 其中 N 为路径字符数。
     * 线程安全：无状态方法，线程安全。
     * 是否分配归一缓冲：使用 StringBuilder 构建结果。
     */
    private NormalizationResult normalizeNeutralPath(String path, boolean resolveParentReferences) {
        boolean hasEmptySegment = false;
        boolean isRootEscape = false;
        StringBuilder sb = new StringBuilder(path.length());

        boolean isAbsolute = path.startsWith("/") || path.startsWith("\\");
        boolean prevIsSeparator = false;

        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            boolean isSep = (c == '/' || c == '\\');

            if (isSep) {
                if (!prevIsSeparator) {
                    sb.append('/');
                    prevIsSeparator = true;
                } else if (i > 0) {
                    hasEmptySegment = true;
                }
            } else {
                sb.append(c);
                prevIsSeparator = false;
            }
        }

        String folded = sb.toString();
        List<String> segments = extractSegments(folded, POSIX_SEPARATOR);
        List<String> resolvedSegments = new ArrayList<>();

        for (String seg : segments) {
            if (seg.isEmpty()) {
            } else if (seg.equals(".")) {
            } else if (seg.equals("..")) {
                if (resolveParentReferences) {
                    if (!resolvedSegments.isEmpty() && !resolvedSegments.get(resolvedSegments.size() - 1).equals("..")) {
                        resolvedSegments.remove(resolvedSegments.size() - 1);
                    } else if (!isAbsolute) {
                        resolvedSegments.add("..");
                    } else {
                        isRootEscape = true;
                    }
                } else {
                    resolvedSegments.add("..");
                }
            } else {
                resolvedSegments.add(seg);
            }
        }

        StringBuilder result = new StringBuilder();
        StringBuilder display = new StringBuilder();

        if (isAbsolute) {
            result.append('/');
            display.append('/');
        }

        if (!resolvedSegments.isEmpty()) {
            result.append(String.join("/", resolvedSegments));
            display.append(String.join("/", resolvedSegments));
        }

        if (result.length() == 0) {
            result.append('.');
            display.append('.');
        }

        return new NormalizationResult(result.toString(), display.toString(), hasEmptySegment, isRootEscape);
    }

    /**
     * 提取路径段。
     * 盘符归一：不涉及。
     * 双分隔符折叠：依赖已折叠的输入。
     * 最坏情况段数线性上界：O(N) 其中 N 为路径字符数。
     * 线程安全：无状态方法，线程安全。
     * 是否分配归一缓冲：使用 ArrayList 存储段。
     */
    private List<String> extractSegments(String path, String separator) {
        if (path == null || path.isEmpty()) {
            return Collections.emptyList();
        }
        String[] parts = path.split(separator.equals("\\") ? "\\\\" : separator, -1);
        return Arrays.asList(parts);
    }

    /**
     * 判断是否为 Windows 分隔符。
     * 盘符归一：不涉及。
     * 双分隔符折叠：用于识别分隔符。
     * 最坏情况段数线性上界：O(1)。
     * 线程安全：无状态方法，线程安全。
     * 是否分配归一缓冲：不分配。
     */
    private boolean isWindowsSeparator(char c) {
        return c == '\\' || c == '/';
    }

    public static int getMaxPathBytes() {
        return MAX_PATH_BYTES;
    }

    public static int getMaxSegmentDepth() {
        return MAX_SEGMENT_DEPTH;
    }

    private static class NormalizationResult {
        final String normalizedPath;
        final String displayPath;
        final boolean hasEmptySegment;
        final boolean isRootEscape;

        NormalizationResult(String normalizedPath, String displayPath, boolean hasEmptySegment, boolean isRootEscape) {
            this.normalizedPath = normalizedPath;
            this.displayPath = displayPath;
            this.hasEmptySegment = hasEmptySegment;
            this.isRootEscape = isRootEscape;
        }
    }
}
