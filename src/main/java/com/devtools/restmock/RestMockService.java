package com.devtools.restmock;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class RestMockService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_TOO_MANY_RULES = "TOO_MANY_RULES";
    private static final String ERROR_CODE_RULE_TOO_LARGE = "RULE_TOO_LARGE";
    private static final String ERROR_CODE_INVALID_METHOD = "INVALID_METHOD";
    private static final String ERROR_CODE_INVALID_PATH = "INVALID_PATH";
    private static final String ERROR_CODE_INVALID_STATUS_CODE = "INVALID_STATUS_CODE";
    private static final String ERROR_CODE_INVALID_HEADER = "INVALID_HEADER";
    private static final String ERROR_CODE_INVALID_BODY_TEMPLATE = "INVALID_BODY_TEMPLATE";

    private static final List<String> SUPPORTED_METHODS = Arrays.asList(
            "GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS", "TRACE"
    );

    private static final Set<Integer> VALID_STATUS_CODE_RANGES = new HashSet<>(
            Arrays.asList(100, 101, 102, 103,
                    200, 201, 202, 203, 204, 205, 206, 207, 208, 226,
                    300, 301, 302, 303, 304, 305, 306, 307, 308,
                    400, 401, 402, 403, 404, 405, 406, 407, 408, 409, 410, 411, 412, 413, 414, 415, 416, 417, 418,
                    421, 422, 423, 424, 425, 426, 428, 429, 431, 451,
                    500, 501, 502, 503, 504, 505, 506, 507, 508, 510, 511)
    );

    private static final Set<String> DISALLOWED_HEADERS = new HashSet<>(
            Arrays.asList("connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
                    "te", "trailer", "transfer-encoding", "upgrade")
    );

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{([a-zA-Z_][a-zA-Z0-9_]*)\\}\\}");

    /**
     * 校验 Mock 规则配置草稿，生成规范化摘要与冲突检测结果。
     *
     * 规则优先级：按规则中 priority 字段（或默认 0）进行优先级排序，
     * 优先级数值越大优先级越高；冲突检测时，相同方法与重叠路径模式
     * 的规则组中，若存在多条同优先级规则，则标记为冲突。
     *
     * 冲突检测顺序：
     * 1. 先校验单条规则的语法与约束（方法、路径、状态码、头表、体模板）
     * 2. 再按 HTTP 方法分组
     * 3. 在同方法组内，两两比较路径模式是否存在包含或重叠关系
     * 4. 若存在重叠且优先级相同，则标记为路径冲突
     *
     * 最坏情况规则数乘路径长度上界：
     * 默认配置下，规则数量 100 * 单规则字节 64KB = 6.4MB；
     * 冲突检测复杂度 O(n^2 * L)，n 为规则数，L 为路径模式平均长度。
     *
     * 路径匹配语法切片：
     * - 支持静态路径：/api/users
     * - 支持路径参数：/api/users/{id}、/api/{resource}/{id}
     * - 支持通配符：/api/*、/api/**（** 匹配多层路径段）
     * - 路径必须以 / 开头，使用正斜杠 / 作为分隔符
     *
     * 线程安全：该方法无状态，可在多线程环境下并发调用；
     * 是否缓存编译后规则：不缓存，每次调用重新解析所有规则。
     *
     * 延迟或概率响应契约：本服务仅做配置校验与摘要，不执行响应延迟或
     * 概率选择的运行时逻辑；相关字段仅做存在性校验，不验证运行时语义。
     *
     * @param request 校验请求，包含规则列表及可选的数量与大小限制
     * @return 校验结果，包含摘要、冲突列表与错误列表
     */
    public RestMockValidateResult validate(RestMockValidateRequest request) {
        validateRequest(request);

        int maxRuleCount = request.maxRuleCountOrDefault();
        int maxRuleBytes = request.maxRuleBytesOrDefault();
        List<MockRule> rules = request.rules();
        boolean enableConflictDetection = request.enablePathConflictDetectionOrDefault();

        if (rules == null) {
            throw new RestMockException(
                    ERROR_CODE_NULL_INPUT,
                    "Rules list cannot be null"
            );
        }

        if (rules.size() > maxRuleCount) {
            throw new RestMockException(
                    ERROR_CODE_TOO_MANY_RULES,
                    "Rule count exceeds limit: " + rules.size() + " > " + maxRuleCount,
                    truncateForError(rules.toString()),
                    rules.size() - 1
            );
        }

        List<RuleSummary> summaries = new ArrayList<>();
        List<ValidationError> validationErrors = new ArrayList<>();
        List<ValidatedRule> validatedRules = new ArrayList<>();

        for (int i = 0; i < rules.size(); i++) {
            MockRule rule = rules.get(i);
            int ruleBytes = estimateRuleBytes(rule);

            if (ruleBytes > maxRuleBytes) {
                validationErrors.add(new ValidationError(
                        ERROR_CODE_RULE_TOO_LARGE,
                        "Rule at index " + i + " exceeds size limit: " + ruleBytes + " > " + maxRuleBytes,
                        i,
                        "body",
                        truncateForError(rule.body() != null ? rule.body() : "")
                ));
                continue;
            }

            ValidationResult validationResult = validateSingleRule(rule, i);

            if (!validationResult.errors.isEmpty()) {
                validationErrors.addAll(validationResult.errors);
            }

            if (validationResult.isValid) {
                validatedRules.add(new ValidatedRule(rule, i, validationResult.summary));
                summaries.add(validationResult.summary);
            }
        }

        List<RuleConflictInfo> conflicts = new ArrayList<>();
        if (enableConflictDetection) {
            conflicts = detectConflicts(validatedRules);
        }

        String normalizedHash = computeNormalizedHash(validatedRules);

        int validCount = validatedRules.size();
        int invalidCount = rules.size() - validCount;

        return new RestMockValidateResult(
                rules.size(),
                validCount,
                invalidCount,
                conflicts.size(),
                summaries,
                conflicts,
                validationErrors,
                normalizedHash
        );
    }

    /**
     * 校验单条 Mock 规则的语法与约束。
     *
     * 规则优先级：单条规则的 priority 字段用于冲突检测时的优先级判定，
     * 本方法仅校验字段存在性与类型正确性。
     *
     * 冲突检测顺序：本方法不处理规则间冲突，仅进行单条规则内的顺序校验：
     * path -> method -> statusCode -> headers -> body
     *
     * 最坏情况：单条规则体大小 64KB，JSON 解析 O(n)，路径验证 O(L)，
     * L 为路径长度。
     *
     * 路径匹配语法切片：校验路径必须以 / 开头，路径参数格式 {name} 必须合法。
     *
     * 线程安全：纯函数，无状态；
     * 是否缓存编译后规则：不缓存。
     *
     * 延迟或概率响应契约：不执行延迟或概率逻辑，仅校验相关字段（若存在）
     * 的语法合法性。
     *
     * @param rule 待校验的 Mock 规则
     * @param index 规则在列表中的索引
     * @return 单条规则的校验结果
     */
    private ValidationResult validateSingleRule(MockRule rule, int index) {
        List<ValidationError> errors = new ArrayList<>();

        if (rule.path() == null || rule.path().isEmpty()) {
            errors.add(new ValidationError(
                    ERROR_CODE_INVALID_PATH,
                    "Path cannot be null or empty",
                    index,
                    "path",
                    null
            ));
            return new ValidationResult(false, errors, null);
        }

        if (!rule.path().startsWith("/")) {
            errors.add(new ValidationError(
                    ERROR_CODE_INVALID_PATH,
                    "Path must start with /",
                    index,
                    "path",
                    rule.path()
            ));
        }

        if (!isValidPathPattern(rule.path())) {
            errors.add(new ValidationError(
                    ERROR_CODE_INVALID_PATH,
                    "Path pattern contains invalid characters or malformed path parameters",
                    index,
                    "path",
                    rule.path()
            ));
        }

        if (rule.method() == null || rule.method().isEmpty()) {
            errors.add(new ValidationError(
                    ERROR_CODE_INVALID_METHOD,
                    "Method cannot be null or empty",
                    index,
                    "method",
                    null
            ));
        } else if (!SUPPORTED_METHODS.contains(rule.method().toUpperCase())) {
            errors.add(new ValidationError(
                    ERROR_CODE_INVALID_METHOD,
                    "Unsupported HTTP method: " + rule.method() +
                    ". Supported methods: " + SUPPORTED_METHODS,
                    index,
                    "method",
                    rule.method()
            ));
        }

        if (rule.statusCode() != null && !VALID_STATUS_CODE_RANGES.contains(rule.statusCode())) {
            errors.add(new ValidationError(
                    ERROR_CODE_INVALID_STATUS_CODE,
                    "Invalid HTTP status code: " + rule.statusCode(),
                    index,
                    "statusCode",
                    String.valueOf(rule.statusCode())
            ));
        }

        if (rule.headers() != null && !rule.headers().isEmpty()) {
            for (Map.Entry<String, String> header : rule.headers().entrySet()) {
                if (header.getKey() == null || header.getKey().isEmpty()) {
                    errors.add(new ValidationError(
                            ERROR_CODE_INVALID_HEADER,
                            "Header name cannot be null or empty",
                            index,
                            "headers",
                            null
                    ));
                } else if (DISALLOWED_HEADERS.contains(header.getKey().toLowerCase())) {
                    errors.add(new ValidationError(
                            ERROR_CODE_INVALID_HEADER,
                            "Disallowed header: " + header.getKey(),
                            index,
                            "headers",
                            header.getKey()
                    ));
                }
            }
        }

        String body = rule.body();
        String bodyTemplateType = rule.bodyTemplateTypeOrDefault();
        List<String> placeholders = new ArrayList<>();
        boolean hasTemplatePlaceholders = false;

        if (body != null && !body.isEmpty()) {
            if ("json".equalsIgnoreCase(bodyTemplateType)) {
                if (!isValidJson(body)) {
                    errors.add(new ValidationError(
                            ERROR_CODE_INVALID_BODY_TEMPLATE,
                            "Invalid JSON syntax in body template",
                            index,
                            "body",
                            truncateForError(body)
                    ));
                }
            }

            Matcher matcher = PLACEHOLDER_PATTERN.matcher(body);
            while (matcher.find()) {
                hasTemplatePlaceholders = true;
                placeholders.add(matcher.group(1));
            }
        }

        String pathType = determinePathType(rule.path());
        Map<String, String> headerSummary = buildHeaderSummary(rule.headers());

        RuleSummary summary = new RuleSummary(
                rule.path(),
                rule.method() != null ? rule.method().toUpperCase() : null,
                rule.statusCode() != null ? rule.statusCode() : 200,
                rule.contentTypeOrDefault(),
                rule.priorityOrDefault(),
                body != null ? body.length() : 0,
                hasTemplatePlaceholders,
                placeholders,
                pathType,
                headerSummary
        );

        return new ValidationResult(errors.isEmpty(), errors, summary);
    }

    /**
     * 检测规则之间的路径冲突。
     *
     * 规则优先级：同方法、重叠路径的规则组中，若存在多个同优先级规则，
     * 则标记为冲突。高优先级规则覆盖低优先级规则不视为冲突。
     *
     * 冲突检测顺序：
     * 1. 按 method 分组
     * 2. 对每组中的规则按路径模式排序（静态路径优先，然后路径参数，最后通配符）
     * 3. 两两比较路径模式，判断是否存在包含关系或重叠关系
     * 4. 对重叠的规则检查优先级，若优先级相同则报告冲突
     *
     * 最坏情况：规则数 n，两两比较 O(n^2)，每次路径比较 O(L)，
     * L 为路径模式长度。默认 100 条规则时，100*100*L = 10000*L 次操作。
     *
     * 路径匹配语法切片：
     * - 完全相同的路径模式视为冲突
     * - 通配符路径包含具体路径时视为重叠
     * - 路径参数模式与静态路径在同位置时视为重叠
     *
     * 线程安全：纯函数，无状态；
     * 是否缓存编译后规则：不缓存。
     *
     * @param rules 已通过单条校验的规则列表
     * @return 冲突信息列表
     */
    private List<RuleConflictInfo> detectConflicts(List<ValidatedRule> rules) {
        List<RuleConflictInfo> conflicts = new ArrayList<>();

        Map<String, List<ValidatedRule>> methodGroups = new LinkedHashMap<>();
        for (ValidatedRule vr : rules) {
            String method = vr.rule.method() != null ? vr.rule.method().toUpperCase() : "UNKNOWN";
            methodGroups.computeIfAbsent(method, k -> new ArrayList<>()).add(vr);
        }

        for (Map.Entry<String, List<ValidatedRule>> entry : methodGroups.entrySet()) {
            String method = entry.getKey();
            List<ValidatedRule> groupRules = entry.getValue();

            Set<List<Integer>> reportedConflictGroups = new HashSet<>();

            for (int i = 0; i < groupRules.size(); i++) {
                for (int j = i + 1; j < groupRules.size(); j++) {
                    ValidatedRule r1 = groupRules.get(i);
                    ValidatedRule r2 = groupRules.get(j);

                    if (pathsOverlap(r1.rule.path(), r2.rule.path())) {
                        if (Integer.valueOf(r1.rule.priorityOrDefault()).equals(Integer.valueOf(r2.rule.priorityOrDefault()))) {
                            List<Integer> indices = Arrays.asList(r1.index, r2.index);
                            Collections.sort(indices);

                            if (!reportedConflictGroups.contains(indices)) {
                                reportedConflictGroups.add(indices);

                                String conflictPath = chooseConflictPath(r1.rule.path(), r2.rule.path());
                                String conflictType = determineConflictType(r1.rule.path(), r2.rule.path());

                                conflicts.add(new RuleConflictInfo(
                                        conflictType,
                                        conflictPath,
                                        method,
                                        indices,
                                        "Rules at indices " + r1.index + " and " + r2.index +
                                        " have overlapping path patterns with the same priority (" +
                                        r1.rule.priorityOrDefault() + ")",
                                        "Increase the priority of one rule or adjust path patterns to avoid overlap"
                                ));
                            }
                        }
                    }
                }
            }
        }

        return conflicts;
    }

    /**
     * 判断两个路径模式是否存在重叠关系。
     *
     * 规则优先级：本方法仅判断路径模式关系，不涉及优先级判断。
     *
     * 冲突检测顺序：本方法是冲突检测的核心比较函数，
     * 按先整体匹配、再分段比较的顺序执行。
     *
     * 最坏情况：路径长度 L1 和 L2，分段比较 O(max(L1, L2))。
     *
     * 路径匹配语法切片：
     * - ** 匹配零个或多个路径段
     * - * 匹配单个路径段内的任意内容
     * - {name} 匹配单个路径段
     *
     * 线程安全：纯函数，无状态。
     */
    private boolean pathsOverlap(String path1, String path2) {
        if (path1.equals(path2)) {
            return true;
        }

        if (path1.equals("/**") || path2.equals("/**")) {
            return true;
        }

        if (path1.equals("/*") || path2.equals("/*")) {
            String[] segments1 = path1.split("/");
            String[] segments2 = path2.split("/");

            if (path1.equals("/*") && segments2.length == 2) {
                return true;
            }
            if (path2.equals("/*") && segments1.length == 2) {
                return true;
            }
        }

        String[] segments1 = path1.substring(1).split("/");
        String[] segments2 = path2.substring(1).split("/");

        return segmentsOverlap(segments1, segments2, 0, 0);
    }

    private boolean segmentsOverlap(String[] segs1, String[] segs2, int i, int j) {
        if (i >= segs1.length && j >= segs2.length) {
            return true;
        }

        if (i >= segs1.length) {
            return false;
        }

        if (j >= segs2.length) {
            if (segs1[i].equals("**")) {
                return segmentsOverlap(segs1, segs2, i + 1, j);
            }
            return false;
        }

        String s1 = segs1[i];
        String s2 = segs2[j];

        if (s1.equals("**")) {
            return segmentsOverlap(segs1, segs2, i + 1, j) ||
                   segmentsOverlap(segs1, segs2, i, j + 1) ||
                   segmentsOverlap(segs1, segs2, i + 1, j + 1);
        }

        if (s2.equals("**")) {
            return segmentsOverlap(segs1, segs2, i, j + 1) ||
                   segmentsOverlap(segs1, segs2, i + 1, j) ||
                   segmentsOverlap(segs1, segs2, i + 1, j + 1);
        }

        if (segmentsMatch(s1, s2)) {
            return segmentsOverlap(segs1, segs2, i + 1, j + 1);
        }

        return false;
    }

    private boolean segmentsMatch(String s1, String s2) {
        if (s1.equals("*") || s2.equals("*")) {
            return true;
        }

        if (isPathVariable(s1) || isPathVariable(s2)) {
            return true;
        }

        return s1.equals(s2);
    }

    private boolean isPathVariable(String segment) {
        return segment.startsWith("{") && segment.endsWith("}") && segment.length() > 2;
    }

    private String chooseConflictPath(String path1, String path2) {
        String[] segs1 = path1.substring(1).split("/");
        String[] segs2 = path2.substring(1).split("/");

        if (segs1.length < segs2.length) {
            return path1;
        } else if (segs2.length < segs1.length) {
            return path2;
        }

        boolean p1HasWildcard = path1.contains("*") || path1.contains("{");
        boolean p2HasWildcard = path2.contains("*") || path2.contains("{");

        if (p1HasWildcard && !p2HasWildcard) {
            return path1;
        } else if (p2HasWildcard && !p1HasWildcard) {
            return path2;
        }

        return path1;
    }

    private String determineConflictType(String path1, String path2) {
        if (path1.equals(path2)) {
            return "EXACT_PATH";
        }
        if (path1.contains("**") || path2.contains("**")) {
            return "WILDCARD_OVERLAP";
        }
        if (path1.contains("*") || path2.contains("*")) {
            return "SINGLE_WILDCARD_OVERLAP";
        }
        return "PATH_PARAM_OVERLAP";
    }

    private boolean isValidPathPattern(String path) {
        if (path == null) {
            return false;
        }

        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (!isValidPathChar(c)) {
                return false;
            }
        }

        String[] segments = path.substring(1).split("/", -1);
        for (String segment : segments) {
            if (segment.isEmpty() && !path.equals("/")) {
                return false;
            }
            if (segment.contains("{") || segment.contains("}")) {
                if (!isValidPathVariable(segment)) {
                    return false;
                }
            }
        }

        return true;
    }

    private boolean isValidPathChar(char c) {
        return c == '/' || c == '{' || c == '}' || c == '*' || c == '-' || c == '.' ||
               c == '_' || Character.isLetterOrDigit(c);
    }

    private boolean isValidPathVariable(String segment) {
        int braceDepth = 0;
        int paramStart = -1;

        for (int i = 0; i < segment.length(); i++) {
            char c = segment.charAt(i);
            if (c == '{') {
                if (braceDepth > 0) {
                    return false;
                }
                braceDepth++;
                paramStart = i + 1;
            } else if (c == '}') {
                if (braceDepth != 1) {
                    return false;
                }
                if (paramStart == i) {
                    return false;
                }
                String paramName = segment.substring(paramStart, i);
                if (!isValidParamName(paramName)) {
                    return false;
                }
                braceDepth--;
                paramStart = -1;
            } else if (braceDepth == 0) {
                if (c == '*' || c == '.') {
                } else if (!Character.isLetterOrDigit(c) && c != '-' && c != '_') {
                    return false;
                }
            }
        }

        return braceDepth == 0;
    }

    private boolean isValidParamName(String name) {
        if (name.isEmpty()) {
            return false;
        }
        char first = name.charAt(0);
        if (!Character.isLetter(first) && first != '_') {
            return false;
        }
        for (int i = 1; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') {
                return false;
            }
        }
        return true;
    }

    private boolean isValidJson(String json) {
        String trimmed = json.trim();
        if (trimmed.isEmpty()) {
            return false;
        }

        char first = trimmed.charAt(0);
        char last = trimmed.charAt(trimmed.length() - 1);

        if ((first == '{' && last == '}') || (first == '[' && last == ']')) {
            return isValidJsonStructure(trimmed);
        }

        return isValidJsonPrimitive(trimmed);
    }

    private boolean isValidJsonStructure(String json) {
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;

        for (int i = 0; i < json.length(); i++) {
            char c = json.charAt(i);

            if (escaped) {
                escaped = false;
                continue;
            }

            if (inString) {
                if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }

            if (c == '"') {
                inString = true;
            } else if (c == '{' || c == '[') {
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
                if (depth < 0) {
                    return false;
                }
            }
        }

        return depth == 0 && !inString;
    }

    private boolean isValidJsonPrimitive(String value) {
        if (value.equals("null") || value.equals("true") || value.equals("false")) {
            return true;
        }
        if (value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2) {
            return true;
        }
        try {
            Double.parseDouble(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private String determinePathType(String path) {
        if (path.contains("**")) {
            return "MULTI_SEGMENT_WILDCARD";
        }
        if (path.contains("*")) {
            return "SINGLE_SEGMENT_WILDCARD";
        }
        if (path.contains("{")) {
            return "PATH_PARAMETER";
        }
        return "STATIC";
    }

    private Map<String, String> buildHeaderSummary(Map<String, String> headers) {
        if (headers == null || headers.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<String, String> summary = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            String value = entry.getValue();
            if (value != null && value.length() > 30) {
                summary.put(entry.getKey(), value.substring(0, 27) + "...");
            } else {
                summary.put(entry.getKey(), value);
            }
        }
        return summary;
    }

    private int estimateRuleBytes(MockRule rule) {
        int size = 0;
        if (rule.path() != null) size += rule.path().getBytes(StandardCharsets.UTF_8).length;
        if (rule.method() != null) size += rule.method().getBytes(StandardCharsets.UTF_8).length;
        if (rule.body() != null) size += rule.body().getBytes(StandardCharsets.UTF_8).length;
        if (rule.contentType() != null) size += rule.contentType().getBytes(StandardCharsets.UTF_8).length;
        if (rule.headers() != null) {
            for (Map.Entry<String, String> h : rule.headers().entrySet()) {
                if (h.getKey() != null) size += h.getKey().getBytes(StandardCharsets.UTF_8).length;
                if (h.getValue() != null) size += h.getValue().getBytes(StandardCharsets.UTF_8).length;
            }
        }
        return size;
    }

    private String computeNormalizedHash(List<ValidatedRule> rules) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            StringBuilder sb = new StringBuilder();

            for (ValidatedRule vr : rules) {
                sb.append(vr.rule.path()).append("|");
                sb.append(vr.rule.method() != null ? vr.rule.method().toUpperCase() : "").append("|");
                sb.append(vr.rule.priorityOrDefault()).append("|");
                sb.append(vr.rule.statusCode() != null ? vr.rule.statusCode() : 200).append("\n");
            }

            md.update(sb.toString().getBytes(StandardCharsets.UTF_8));
            byte[] digest = md.digest();

            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString().substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            return "";
        }
    }

    private void validateRequest(RestMockValidateRequest request) {
        if (request == null) {
            throw new RestMockException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
    }

    private String truncateForError(String input) {
        if (input == null) {
            return "";
        }
        if (input.length() <= 60) {
            return input;
        }
        return input.substring(0, 57) + "...";
    }

    private static class ValidatedRule {
        final MockRule rule;
        final int index;
        final RuleSummary summary;

        ValidatedRule(MockRule rule, int index, RuleSummary summary) {
            this.rule = rule;
            this.index = index;
            this.summary = summary;
        }
    }

    private static class ValidationResult {
        final boolean isValid;
        final List<ValidationError> errors;
        final RuleSummary summary;

        ValidationResult(boolean isValid, List<ValidationError> errors, RuleSummary summary) {
            this.isValid = isValid;
            this.errors = errors;
            this.summary = summary;
        }
    }
}
