package com.devtools.ignorepat;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

@Service
public class IgnorePatService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_TOO_MANY_PATTERNS = "TOO_MANY_PATTERNS";
    private static final String ERROR_CODE_PATTERN_TOO_LONG = "PATTERN_TOO_LONG";
    private static final String ERROR_CODE_INVALID_ESCAPE = "INVALID_ESCAPE";
    private static final String ERROR_CODE_NEGATION_LIMIT_EXCEEDED = "NEGATION_LIMIT_EXCEEDED";

    private static final int MIN_PATTERN_COUNT = 1;
    private static final int MIN_PATTERN_LENGTH = 1;
    private static final int MAX_NEGATION_DEPTH = 2;

    /**
     * 解释 .gitignore 风格的模式列表，生成人类可读的说明。
     * 
     * 否定规则组合顺序：按模式出现顺序依次解释，否定规则前的包含规则作为前置
     * 上下文，连续否定超过两层时抛出 NEGATION_LIMIT_EXCEEDED 错误；
     * 包含规则效果为"忽略匹配项"，否定规则效果为"取消忽略匹配项"。
     * 
     * ** 与单层 * 差异：单层 * 仅匹配单个路径段内的任意字符（不含路径分隔符），
     * ** 可匹配零个或多个完整路径段，可出现在路径开头、中间或结尾。
     * 
     * 最坏情况模式数量与长度乘积上界：默认配置下为 200 * 512 = 102400 字符，
     * 可通过请求参数 maxPatternCount 与 maxPatternLength 自定义。
     * 
     * 路径分隔符与盘符：统一使用正斜杠 / 作为路径分隔符，不处理 Windows 盘符
     * 如 C: 等；DOC 中明确声明此限制。
     * 
     * 线程安全：无状态，可在多线程环境下并发调用；
     * 批量模式独立解析：每个模式独立解析，不共享状态，顺序影响否定上下文深度。
     * 
     * @param request 解释请求，包含模式列表及可选的数量与长度限制
     * @return 解释结果，包含每个模式的可读说明
     */
    public IgnorePatExplainResult explain(IgnorePatExplainRequest request) {
        validateRequest(request);
        int maxPatternCount = request.maxPatternCountOrDefault();
        int maxPatternLength = request.maxPatternLengthOrDefault();
        List<String> patterns = request.patterns();

        if (patterns.size() > maxPatternCount) {
            throw new IgnorePatException(
                    ERROR_CODE_TOO_MANY_PATTERNS,
                    "Pattern count exceeds limit: " + patterns.size() + " > " + maxPatternCount,
                    truncateForError(patterns.toString()),
                    patterns.size() - 1
            );
        }

        List<PatternExplanation> explanations = new ArrayList<>();
        int consecutiveNegations = 0;

        for (int i = 0; i < patterns.size(); i++) {
            String pattern = patterns.get(i);
            if (pattern.length() > maxPatternLength) {
                throw new IgnorePatException(
                        ERROR_CODE_PATTERN_TOO_LONG,
                        "Pattern at index " + i + " exceeds length limit: " + pattern.length() + " > " + maxPatternLength,
                        truncateForError(pattern),
                        i
                );
            }

            PatternExplanation explanation = explainSinglePattern(pattern, i, consecutiveNegations);

            if (explanation.isNegation()) {
                consecutiveNegations++;
                if (consecutiveNegations > MAX_NEGATION_DEPTH) {
                    throw new IgnorePatException(
                            ERROR_CODE_NEGATION_LIMIT_EXCEEDED,
                            "Consecutive negations exceed limit of " + MAX_NEGATION_DEPTH + " at index " + i,
                            truncateForError(pattern),
                            i
                    );
                }
            } else {
                consecutiveNegations = 0;
            }

            explanations.add(explanation);
        }

        long supportedCount = explanations.stream().filter(PatternExplanation::supported).count();
        long unsupportedCount = explanations.size() - supportedCount;

        return new IgnorePatExplainResult(
                patterns.size(),
                (int) supportedCount,
                (int) unsupportedCount,
                explanations
        );
    }

    /**
     * 解释单个模式。
     * 
     * 否定规则组合顺序：当前否定规则的深度通过 consecutiveNegations 参数传入，
     * 用于判断是否超过最大否定深度；返回的 isNegation 标识供调用方累计。
     * 
     * ** 与单层 * 差异：通过检测模式中是否存在 "**" 或 "*" 分别处理，
     * 单层 * 不跨路径段，** 跨路径段匹配。
     * 
     * 最坏情况单个模式长度上界：maxPatternLength 决定，默认 512。
     * 
     * 路径分隔符：以 / 为路径段边界，尾斜杠标识目录仅匹配模式。
     * 
     * 线程安全：无状态，每次调用独立；
     * 批量模式独立解析：单个模式解析不影响其他模式，但 isNegation 结果会
     * 影响连续否定计数，由调用方维护。
     */
    private PatternExplanation explainSinglePattern(String pattern, int index, int consecutiveNegations) {
        String workingPattern = pattern.trim();

        if (workingPattern.isEmpty()) {
            return new PatternExplanation(
                    pattern,
                    index,
                    false,
                    false,
                    false,
                    "无效果",
                    "空模式不匹配任何路径",
                    "空模式"
            );
        }

        if (workingPattern.startsWith("#")) {
            return new PatternExplanation(
                    pattern,
                    index,
                    true,
                    false,
                    false,
                    "注释",
                    "以 # 开头的行视为注释，不参与匹配",
                    null
            );
        }

        boolean isNegation = false;
        String effectivePattern = workingPattern;

        if (workingPattern.startsWith("!")) {
            isNegation = true;
            effectivePattern = workingPattern.substring(1);
        }

        if (effectivePattern.startsWith("\\!") || effectivePattern.startsWith("\\#")) {
            effectivePattern = effectivePattern.substring(1);
        }

        if (containsInvalidEscape(effectivePattern)) {
            throw new IgnorePatException(
                    ERROR_CODE_INVALID_ESCAPE,
                    "Invalid escape sequence in pattern at index " + index,
                    truncateForError(pattern),
                    index
            );
        }

        boolean isDirectoryOnly = effectivePattern.endsWith("/");
        if (isDirectoryOnly) {
            effectivePattern = effectivePattern.substring(0, effectivePattern.length() - 1);
        }

        String effect = isNegation ? "取消忽略" : "忽略";
        String detail = buildDetail(effectivePattern, isDirectoryOnly, isNegation);
        boolean supported = isSupportedPattern(effectivePattern);
        String unsupportedReason = supported ? null : "模式包含未实现的高级特性";

        return new PatternExplanation(
                pattern,
                index,
                supported,
                isNegation,
                isDirectoryOnly,
                effect,
                detail,
                unsupportedReason
        );
    }

    /**
     * 构建模式详细说明。
     * 
     * 否定规则组合顺序：isNegation 参数决定使用"取消忽略"还是"忽略"动词；
     * 细节说明中会反映是否包含 ** 跨段匹配或 * 单段匹配。
     * 
     * ** 与单层 * 差异：通过 hasDoubleStar 和 hasSingleStar 分别判断，
     * 在 detail 中明确描述匹配范围。
     * 
     * 最坏情况长度：effectivePattern 长度不超过 maxPatternLength。
     * 
     * 路径分隔符：以 / 分隔路径段，hasPath 标识是否为路径模式。
     * 
     * 线程安全：纯函数，无状态；
     * 批量模式独立解析：每次调用独立，无副作用。
     */
    private String buildDetail(String effectivePattern, boolean isDirectoryOnly, boolean isNegation) {
        StringBuilder sb = new StringBuilder();

        if (isNegation) {
            sb.append("对匹配的路径取消忽略；");
        } else {
            sb.append("忽略匹配的路径；");
        }

        boolean hasDoubleStar = effectivePattern.contains("**");
        boolean hasSingleStar = effectivePattern.contains("*") && !hasDoubleStar;
        boolean hasQuestion = effectivePattern.contains("?");
        boolean hasPath = effectivePattern.contains("/");
        boolean isAnchored = effectivePattern.startsWith("/") || (hasPath && !hasDoubleStar);

        if (hasDoubleStar) {
            sb.append("使用 ** 跨路径段匹配");
        } else if (hasSingleStar) {
            sb.append("使用 * 在单个路径段内匹配");
        }

        if (hasQuestion) {
            if (hasDoubleStar || hasSingleStar) {
                sb.append("，并使用 ? 匹配单个字符");
            } else {
                sb.append("使用 ? 匹配单个字符");
            }
        }

        if (isDirectoryOnly) {
            sb.append("；仅匹配目录");
        }

        if (isAnchored) {
            sb.append("；相对于仓库根目录匹配");
        } else if (!hasDoubleStar && !hasPath) {
            sb.append("；在任意目录层级匹配");
        }

        sb.append("；模式文本: ").append(effectivePattern);

        return sb.toString();
    }

    /**
     * 检查模式是否在支持子集内。
     * 
     * 否定规则组合顺序：不影响支持性判断，仅由模式内容决定。
     * 
     * ** 与单层 * 差异：两者均支持，本方法不区分。
     * 
     * 最坏情况复杂度：O(n)，n 为模式长度。
     * 
     * 路径分隔符：不影响支持性判断。
     * 
     * 线程安全：纯函数，无状态；
     * 批量模式独立解析：每次调用独立。
     */
    private boolean isSupportedPattern(String pattern) {
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (isUnsupportedChar(c)) {
                return false;
            }
            if (c == '\\' && i + 1 < pattern.length()) {
                char next = pattern.charAt(i + 1);
                if (!isValidEscapeTarget(next)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isUnsupportedChar(char c) {
        return c == '[' || c == ']';
    }

    private boolean isValidEscapeTarget(char c) {
        return c == '!' || c == '#' || c == '\\' || c == '*' || c == '?' || c == ' ';
    }

    /**
     * 检查是否包含非法转义序列。
     * 
     * 否定规则组合顺序：不影响。
     * 
     * ** 与单层 * 差异：不影响。
     * 
     * 最坏情况复杂度：O(n)。
     * 
     * 路径分隔符：不影响。
     * 
     * 线程安全：纯函数；
     * 批量模式独立解析：每次调用独立。
     */
    private boolean containsInvalidEscape(String pattern) {
        for (int i = 0; i < pattern.length(); i++) {
            if (pattern.charAt(i) == '\\') {
                if (i + 1 >= pattern.length()) {
                    return true;
                }
                char next = pattern.charAt(i + 1);
                if (!isValidEscapeTarget(next)) {
                    return true;
                }
                i++;
            }
        }
        return false;
    }

    private void validateRequest(IgnorePatExplainRequest request) {
        if (request == null) {
            throw new IgnorePatException(ERROR_CODE_NULL_INPUT, "Request cannot be null", "");
        }
        if (request.patterns() == null) {
            throw new IgnorePatException(ERROR_CODE_NULL_INPUT, "Patterns list cannot be null", "");
        }

        if (request.maxPatternCount() != null && request.maxPatternCount() < MIN_PATTERN_COUNT) {
            throw new IgnorePatException(
                    ERROR_CODE_TOO_MANY_PATTERNS,
                    "maxPatternCount must be at least " + MIN_PATTERN_COUNT,
                    ""
            );
        }
        if (request.maxPatternLength() != null && request.maxPatternLength() < MIN_PATTERN_LENGTH) {
            throw new IgnorePatException(
                    ERROR_CODE_PATTERN_TOO_LONG,
                    "maxPatternLength must be at least " + MIN_PATTERN_LENGTH,
                    ""
            );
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
}
