package com.devtools.pathjoin;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

@Service
public class PathJoinService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_TOO_MANY_SEGMENTS = "TOO_MANY_SEGMENTS";
    private static final String ERROR_CODE_RESULT_TOO_LONG = "RESULT_TOO_LONG";
    private static final String ERROR_CODE_PATH_TRAVERSAL = "PATH_TRAVERSAL";
    private static final String ERROR_CODE_INVALID_SCHEME = "INVALID_SCHEME";
    private static final String ERROR_CODE_INVALID_PARAMETER = "INVALID_PARAMETER";
    private static final String ERROR_CODE_INVALID_ENCODING = "INVALID_ENCODING";

    private static final Set<String> ALLOWED_SCHEMES = new HashSet<>(Arrays.asList(
            "http", "https", "ftp", "ftps", "sftp", "file", "ws", "wss", "mailto"
    ));

    /**
     * 拼接并规范化多段路径。
     * 
     * 绝对片段覆盖顺序：当 allowAbsoluteOverride 为 true 时，从左向右扫描，
     * 遇到最后一个绝对片段（URL 含 scheme 或文件路径以 / 或盘符开头）时，
     * 丢弃之前的所有路径片段，从该位置重新开始拼接；
     * 编码往返边界：根据 encodingPolicy 决定是否对百分号编码进行归一化处理，
     * PRESERVE 保持原样，DECODE_REENCODE 解码后重编码，NORMALIZE_TO_UPPERCASE 统一大写；
     * 最坏情况片段数线性上界：maxSegments 参数控制，默认 50，扫描和消解均为 O(n)。
     * 
     * 双斜杠折叠：连续分隔符折叠为单个分隔符（URL 中 scheme 后的 // 除外）；
     * 空片段处理：路径段间的空片段（如 "a//b" 中的空段）被忽略，首尾空片段影响绝对/相对判断；
     * 线程安全：无状态，可在多线程环境下并发调用；
     * 是否分配临时缓冲：使用 LinkedList 作为消解栈，StringBuilder 构建结果，
     * 临时缓冲大小与片段数线性相关。
     * 
     * @param request 拼接请求，包含片段列表及选项
     * @return 规范化拼接结果
     */
    public PathJoinResult join(PathJoinRequest request) {
        validateRequest(request);

        List<String> segments = request.segments();
        PathMode mode = request.modeOrDefault();
        boolean allowAbsoluteOverride = request.allowAbsoluteOverrideOrDefault();
        boolean rejectDotDot = request.rejectDotDotOrDefault();
        boolean preserveTrailingSlash = request.preserveTrailingSlashOrDefault();
        EncodingPolicy encodingPolicy = request.encodingPolicyOrDefault();
        int maxSegments = request.maxSegmentsOrDefault();
        int maxTotalLength = request.maxTotalLengthOrDefault();

        if (segments.size() > maxSegments) {
            throw new PathJoinException(
                    ERROR_CODE_TOO_MANY_SEGMENTS,
                    "Segment count exceeds limit: " + segments.size() + " > " + maxSegments,
                    segments.toString(),
                    segments.size() - 1
            );
        }

        for (int i = 0; i < segments.size(); i++) {
            String seg = segments.get(i);
            if (seg == null) {
                throw new PathJoinException(
                        ERROR_CODE_NULL_INPUT,
                        "Segment at index " + i + " is null",
                        "",
                        i
                );
            }
        }

        List<String> effectiveSegments = new ArrayList<>();
        String scheme = null;
        String authority = null;
        boolean hadAbsoluteOverride = false;
        int startIndex = 0;

        if (allowAbsoluteOverride) {
            for (int i = segments.size() - 1; i >= 0; i--) {
                if (isAbsoluteSegment(segments.get(i), mode)) {
                    startIndex = i;
                    hadAbsoluteOverride = (i > 0);
                    break;
                }
            }
        }

        for (int i = startIndex; i < segments.size(); i++) {
            effectiveSegments.add(segments.get(i));
        }

        if (!effectiveSegments.isEmpty()) {
            String first = effectiveSegments.get(0);
            if (mode == PathMode.URL) {
                ParsedUrl parsed = parseUrlFirstSegment(first);
                scheme = parsed.scheme;
                authority = parsed.authority;
                if (parsed.path != null) {
                    effectiveSegments.set(0, parsed.path);
                } else {
                    effectiveSegments.set(0, "");
                }

                if (scheme != null && !ALLOWED_SCHEMES.contains(scheme.toLowerCase())) {
                    throw new PathJoinException(
                            ERROR_CODE_INVALID_SCHEME,
                            "Invalid URI scheme: " + scheme,
                            first,
                            0
                    );
                }
            }
        }

        boolean endsWithSeparator = checkEndsWithSeparator(effectiveSegments, mode);

        Deque<String> normalizedStack = new LinkedList<>();
        boolean isAbsolute = false;
        String windowsDrive = null;

        for (int i = 0; i < effectiveSegments.size(); i++) {
            String segment = effectiveSegments.get(i);
            String processed = applyEncodingPolicy(segment, encodingPolicy, mode);

            if (mode == PathMode.URL) {
                processUrlSegment(processed, normalizedStack, rejectDotDot, i);
            } else if (mode == PathMode.FILE_POSIX) {
                FileParseResult result = processPosixSegment(processed, normalizedStack, rejectDotDot, i, isAbsolute);
                isAbsolute = result.isAbsolute;
            } else {
                FileParseResult result = processWindowsSegment(processed, normalizedStack, rejectDotDot, i, isAbsolute, windowsDrive);
                isAbsolute = result.isAbsolute;
                if (result.drive != null) {
                    windowsDrive = result.drive;
                }
            }
        }

        String joinedPath = buildFinalPath(
                normalizedStack, scheme, authority, windowsDrive, mode,
                preserveTrailingSlash, endsWithSeparator
        );

        if (joinedPath.length() > maxTotalLength) {
            throw new PathJoinException(
                    ERROR_CODE_RESULT_TOO_LONG,
                    "Result length exceeds limit: " + joinedPath.length() + " > " + maxTotalLength,
                    joinedPath,
                    null
            );
        }

        return new PathJoinResult(
                joinedPath,
                mode,
                hadAbsoluteOverride,
                preserveTrailingSlash && endsWithSeparator,
                segments.size(),
                joinedPath.length()
        );
    }

    /**
     * 验证请求参数。
     * 
     * 绝对片段覆盖顺序：不影响验证逻辑；
     * 编码往返边界：不影响验证逻辑；
     * 最坏情况片段数线性上界：不涉及片段数，恒定开销。
     * 
     * 线程安全：无状态；
     * 是否分配临时缓冲：不分配。
     */
    private void validateRequest(PathJoinRequest request) {
        if (request == null) {
            throw new PathJoinException(ERROR_CODE_NULL_INPUT, "Request cannot be null", "");
        }
        if (request.segments() == null) {
            throw new PathJoinException(ERROR_CODE_NULL_INPUT, "Segments list cannot be null", "");
        }
        if (request.maxSegments() != null && request.maxSegments() < 1) {
            throw new PathJoinException(
                    ERROR_CODE_INVALID_PARAMETER,
                    "maxSegments must be at least 1",
                    ""
            );
        }
        if (request.maxTotalLength() != null && request.maxTotalLength() < 1) {
            throw new PathJoinException(
                    ERROR_CODE_INVALID_PARAMETER,
                    "maxTotalLength must be at least 1",
                    ""
            );
        }
    }

    /**
     * 检查片段是否为绝对路径/URL。
     * 
     * 绝对片段覆盖顺序：本方法用于判断是否触发覆盖；
     * 编码往返边界：不检查编码，仅判断结构；
     * 最坏情况片段数线性上界：单个片段检查，恒定开销。
     * 
     * 线程安全：纯函数；
     * 是否分配临时缓冲：不分配。
     */
    private boolean isAbsoluteSegment(String segment, PathMode mode) {
        if (segment == null || segment.isEmpty()) {
            return false;
        }
        if (mode == PathMode.URL) {
            return looksLikeAbsoluteUrl(segment);
        } else if (mode == PathMode.FILE_POSIX) {
            return segment.startsWith("/");
        } else {
            return segment.startsWith("\\") || looksLikeWindowsDrive(segment);
        }
    }

    private boolean looksLikeAbsoluteUrl(String segment) {
        int colonIdx = segment.indexOf(':');
        if (colonIdx > 0 && colonIdx < segment.length() - 1) {
            String maybeScheme = segment.substring(0, colonIdx);
            if (isValidSchemeStart(maybeScheme)) {
                return true;
            }
        }
        return segment.startsWith("//");
    }

    private boolean isValidSchemeStart(String scheme) {
        if (scheme.isEmpty()) return false;
        char first = scheme.charAt(0);
        if (!Character.isLetter(first)) return false;
        for (int i = 1; i < scheme.length(); i++) {
            char c = scheme.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '+' && c != '-' && c != '.') {
                return false;
            }
        }
        return true;
    }

    private boolean looksLikeWindowsDrive(String segment) {
        if (segment.length() < 2) return false;
        char first = segment.charAt(0);
        return ((first >= 'A' && first <= 'Z') || (first >= 'a' && first <= 'z'))
                && segment.charAt(1) == ':';
    }

    /**
     * 解析 URL 首段。
     * 
     * 绝对片段覆盖顺序：仅在首个有效绝对片段上解析 scheme；
     * 编码往返边界：不处理编码，后续由 applyEncodingPolicy 处理；
     * 最坏情况片段数线性上界：单个片段处理，恒定开销。
     * 
     * 线程安全：纯函数；
     * 是否分配临时缓冲：返回的 ParsedUrl 含字符串引用。
     */
    private ParsedUrl parseUrlFirstSegment(String segment) {
        String scheme = null;
        String authority = null;
        String path = segment;

        int colonIdx = segment.indexOf(':');
        if (colonIdx > 0 && colonIdx < segment.length() - 1) {
            String maybeScheme = segment.substring(0, colonIdx);
            if (isValidSchemeStart(maybeScheme)) {
                scheme = maybeScheme;
                String afterScheme = segment.substring(colonIdx + 1);

                if (afterScheme.startsWith("//")) {
                    int pathStart = afterScheme.indexOf('/', 2);
                    if (pathStart == -1) {
                        authority = afterScheme.substring(2);
                        path = "";
                    } else {
                        authority = afterScheme.substring(2, pathStart);
                        path = afterScheme.substring(pathStart);
                    }
                } else {
                    path = afterScheme;
                }
            }
        } else if (segment.startsWith("//")) {
            int pathStart = segment.indexOf('/', 2);
            if (pathStart == -1) {
                authority = segment.substring(2);
                path = "";
            } else {
                authority = segment.substring(2, pathStart);
                path = segment.substring(pathStart);
            }
        }

        return new ParsedUrl(scheme, authority, path);
    }

    /**
     * 检查最后一个片段是否以分隔符结尾。
     * 
     * 绝对片段覆盖顺序：考虑覆盖后的有效片段列表；
     * 编码往返边界：不处理编码，仅检查末尾字符；
     * 最坏情况片段数线性上界：检查最后一个片段，恒定开销。
     * 
     * 线程安全：纯函数；
     * 是否分配临时缓冲：不分配。
     */
    private boolean checkEndsWithSeparator(List<String> segments, PathMode mode) {
        if (segments.isEmpty()) return false;
        String last = segments.get(segments.size() - 1);
        if (mode == PathMode.URL || mode == PathMode.FILE_POSIX) {
            return last.endsWith("/");
        } else {
            return last.endsWith("\\") || last.endsWith("/");
        }
    }

    /**
     * 应用编码策略。
     * 
     * 绝对片段覆盖顺序：不影响；
     * 编码往返边界：根据 policy 决定如何处理百分号编码；
     * PRESERVE 原样保留；
     * DECODE_REENCODE 先解码再用 UTF-8 重编码（非法编码抛出错误）；
     * NORMALIZE_TO_UPPERCASE 保持字符不变但将 %xx 转为大写；
     * 最坏情况片段数线性上界：单个片段长度线性。
     * 
     * 双斜杠折叠：本方法不处理分隔符折叠，由后续路径分割处理；
     * 空片段处理：本方法不处理空片段；
     * 线程安全：纯函数；
     * 是否分配临时缓冲：NORMALIZE_TO_UPPERCASE 可能分配 StringBuilder。
     */
    private String applyEncodingPolicy(String segment, EncodingPolicy policy, PathMode mode) {
        if (segment == null) return "";
        if (mode != PathMode.URL) return segment;

        switch (policy) {
            case PRESERVE:
                return segment;
            case NORMALIZE_TO_UPPERCASE:
                return normalizePercentEncoding(segment);
            case DECODE_REENCODE:
                return decodeReencode(segment);
            default:
                return segment;
        }
    }

    private String normalizePercentEncoding(String segment) {
        StringBuilder sb = new StringBuilder(segment.length());
        int i = 0;
        while (i < segment.length()) {
            char c = segment.charAt(i);
            if (c == '%' && i + 2 < segment.length()) {
                char h1 = segment.charAt(i + 1);
                char h2 = segment.charAt(i + 2);
                if (isHex(h1) && isHex(h2)) {
                    sb.append('%').append(Character.toUpperCase(h1)).append(Character.toUpperCase(h2));
                    i += 3;
                    continue;
                }
            }
            sb.append(c);
            i++;
        }
        return sb.toString();
    }

    private boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'A' && c <= 'F') || (c >= 'a' && c <= 'f');
    }

    private String decodeReencode(String segment) {
        try {
            String decoded = java.net.URLDecoder.decode(segment, java.nio.charset.StandardCharsets.UTF_8);
            return java.net.URLEncoder.encode(decoded, java.nio.charset.StandardCharsets.UTF_8)
                    .replace("+", "%20");
        } catch (Exception e) {
            throw new PathJoinException(
                    ERROR_CODE_INVALID_ENCODING,
                    "Invalid percent encoding in segment",
                    segment
            );
        }
    }

    /**
     * 处理 URL 片段的消解。
     * 
     * 绝对片段覆盖顺序：已在调用方确定有效片段范围；
     * 编码往返边界：已通过 applyEncodingPolicy 处理；
     * 最坏情况片段数线性上界：单个片段长度线性。
     * 
     * 双斜杠折叠：通过 split("/") 自然忽略空段实现；
     * 空片段处理：除首段开头的 / 标识绝对路径外，空段被忽略；
     * 线程安全：无状态；
     * 是否分配临时缓冲：split 创建数组，LinkedList 用作栈。
     */
    private void processUrlSegment(String segment, Deque<String> stack, boolean rejectDotDot, int segIndex) {
        if (segment == null || segment.isEmpty()) return;

        boolean startsWithSlash = segment.startsWith("/");
        String[] parts = segment.split("/");

        if (startsWithSlash && stack.isEmpty()) {
            stack.addFirst("");
        }

        for (String part : parts) {
            if (part == null || part.isEmpty()) continue;

            if (".".equals(part)) {
                continue;
            } else if ("..".equals(part)) {
                if (rejectDotDot) {
                    throw new PathJoinException(
                            ERROR_CODE_PATH_TRAVERSAL,
                            "Path traversal detected: \"..\" is not allowed",
                            segment,
                            segIndex
                    );
                }
                if (!stack.isEmpty() && !"".equals(stack.peekLast())) {
                    stack.removeLast();
                }
            } else {
                stack.addLast(part);
            }
        }
    }

    /**
     * 处理 POSIX 文件路径片段。
     */
    private FileParseResult processPosixSegment(String segment, Deque<String> stack, boolean rejectDotDot, int segIndex, boolean currentAbsolute) {
        if (segment == null || segment.isEmpty()) {
            return new FileParseResult(currentAbsolute, null);
        }

        boolean startsWithSlash = segment.startsWith("/");
        boolean newAbsolute = currentAbsolute || startsWithSlash;

        if (startsWithSlash) {
            stack.clear();
            stack.addFirst("");
        }

        String[] parts = segment.split("/");
        for (String part : parts) {
            if (part == null || part.isEmpty()) continue;
            processFilePart(part, stack, rejectDotDot, segment, segIndex);
        }

        return new FileParseResult(newAbsolute, null);
    }

    /**
     * 处理 Windows 文件路径片段。
     */
    private FileParseResult processWindowsSegment(String segment, Deque<String> stack, boolean rejectDotDot, int segIndex, boolean currentAbsolute, String currentDrive) {
        if (segment == null || segment.isEmpty()) {
            return new FileParseResult(currentAbsolute, currentDrive);
        }

        boolean newAbsolute = currentAbsolute;
        String newDrive = currentDrive;

        if (looksLikeWindowsDrive(segment)) {
            newDrive = segment.substring(0, 2).toUpperCase();
            int idx = 2;
            boolean startRoot = false;
            if (idx < segment.length() && (segment.charAt(idx) == '\\' || segment.charAt(idx) == '/')) {
                startRoot = true;
                idx++;
            }
            newAbsolute = startRoot;
            stack.clear();
            if (startRoot) {
                stack.addFirst("");
            }
            String rest = idx < segment.length() ? segment.substring(idx) : "";
            processWindowsRest(rest, stack, rejectDotDot, segment, segIndex);
        } else if (segment.startsWith("\\") || segment.startsWith("/")) {
            newAbsolute = true;
            stack.clear();
            stack.addFirst("");
            String rest = segment.substring(1);
            processWindowsRest(rest, stack, rejectDotDot, segment, segIndex);
        } else {
            processWindowsRest(segment, stack, rejectDotDot, segment, segIndex);
        }

        return new FileParseResult(newAbsolute, newDrive);
    }

    private void processWindowsRest(String segment, Deque<String> stack, boolean rejectDotDot, String originalSeg, int segIndex) {
        if (segment == null || segment.isEmpty()) return;
        String normalized = segment.replace('\\', '/');
        String[] parts = normalized.split("/");
        for (String part : parts) {
            if (part == null || part.isEmpty()) continue;
            processFilePart(part, stack, rejectDotDot, originalSeg, segIndex);
        }
    }

    private void processFilePart(String part, Deque<String> stack, boolean rejectDotDot, String originalSeg, int segIndex) {
        if (".".equals(part)) {
            return;
        } else if ("..".equals(part)) {
            if (rejectDotDot) {
                throw new PathJoinException(
                        ERROR_CODE_PATH_TRAVERSAL,
                        "Path traversal detected: \"..\" is not allowed",
                        originalSeg,
                        segIndex
                );
            }
            if (!stack.isEmpty() && !"".equals(stack.peekLast())) {
                stack.removeLast();
            }
        } else {
            stack.addLast(part);
        }
    }

    /**
     * 构建最终路径。
     * 
     * 绝对片段覆盖顺序：scheme/authority/drive 已确定；
     * 编码往返边界：已在片段处理时完成；
     * 最坏情况片段数线性上界：栈大小与路径段数线性相关。
     * 
     * 双斜杠折叠：通过 String.join 确保分隔符单一；
     * 空片段处理：栈首空串表示绝对路径根；
     * 线程安全：无状态；
     * 是否分配临时缓冲：StringBuilder 构建结果。
     */
    private String buildFinalPath(
            Deque<String> stack, String scheme, String authority,
            String windowsDrive, PathMode mode,
            boolean preserveTrailingSlash, boolean hadTrailingSeparator
    ) {
        StringBuilder sb = new StringBuilder();

        boolean hasUrlAuthority = false;
        if (mode == PathMode.URL) {
            if (scheme != null) {
                sb.append(scheme).append(':');
            }
            if (authority != null) {
                sb.append("//").append(authority);
                hasUrlAuthority = true;
            }
        } else if (mode == PathMode.FILE_WINDOWS && windowsDrive != null) {
            sb.append(windowsDrive);
        }

        if (stack.isEmpty()) {
            if (mode == PathMode.URL && scheme != null && authority == null) {
                sb.append('/');
            }
            return sb.toString();
        }

        boolean isAbsoluteRoot = stack.size() == 1 && "".equals(stack.peekFirst());
        if (isAbsoluteRoot) {
            if (mode == PathMode.FILE_WINDOWS && windowsDrive != null) {
                sb.append('\\');
            } else {
                sb.append('/');
            }
        } else {
            String separator = (mode == PathMode.FILE_WINDOWS) ? "\\" : "/";
            List<String> parts = new ArrayList<>(stack);
            String joined = String.join(separator, parts);

            if (mode == PathMode.URL) {
                if (hasUrlAuthority) {
                    if (!joined.isEmpty() && !joined.startsWith("/")) {
                        sb.append('/');
                    }
                }
            } else if (mode == PathMode.FILE_WINDOWS && windowsDrive != null && !joined.startsWith("\\")) {
                if (!joined.isEmpty()) {
                    sb.append('\\');
                }
            }
            sb.append(joined);
        }

        if (preserveTrailingSlash && hadTrailingSeparator) {
            char sep = (mode == PathMode.FILE_WINDOWS) ? '\\' : '/';
            int len = sb.length();
            if (len > 0 && sb.charAt(len - 1) != sep) {
                sb.append(sep);
            }
        }

        return sb.toString();
    }

    private static class ParsedUrl {
        final String scheme;
        final String authority;
        final String path;

        ParsedUrl(String scheme, String authority, String path) {
            this.scheme = scheme;
            this.authority = authority;
            this.path = path;
        }
    }

    private static class FileParseResult {
        final boolean isAbsolute;
        final String drive;

        FileParseResult(boolean isAbsolute, String drive) {
            this.isAbsolute = isAbsolute;
            this.drive = drive;
        }
    }
}
