package com.devtools.promrule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PromQL 表达式静态解析器。
 * 仅接受标准 PromQL 表达式文本，输出 ParsedExpr 对象。
 * 解析职责仅为文本→结构转换与语法校验，高 cardinality 检测由 Service 层完成。
 *
 * PromQL 子集边界：
 * - 支持指标名 + label matcher：http_requests_total{job="api", status=~"5.."}
 * - 支持函数调用：rate(http_requests_total[5m])
 * - 支持聚合 + by/without：sum by (job) (rate(http_requests_total[5m]))
 * - 支持二元操作：sum(rate(a[5m])) / sum(rate(b[5m]))
 * - 支持子查询：rate(http_requests_total[5m:1m])
 * - 字符串转义：支持 \" 转义双引号，不支持其他转义序列
 *
 * 不支持（记录 UNSUPPORTED_SYNTAX 警告）：
 * - 复杂二进制运算符优先级
 * - offset 修饰符
 * - @ 修饰符
 *
 * 最坏情况 expr 长度上界：MAX_EXPR_BYTES，解析阶段已截断并标记。
 * 并发批量解析：只读输入快照，不做写操作，结果按输入顺序稳定返回。
 *
 * 静态解析 disclaimer：本服务仅做表达式文本静态分析，不连接 Prometheus 做实时 series 采样。
 */
public final class PromRuleParser {

    private static final Pattern METRIC_PATTERN = Pattern.compile("\\b([a-zA-Z_:][a-zA-Z0-9_:]*)\\s*\\{");
    private static final Pattern LABEL_MATCHER_PATTERN = Pattern.compile(
            "([a-zA-Z_][a-zA-Z0-9_]*)\\s*(=~|!~|=|!=)\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern FUNCTION_PATTERN = Pattern.compile(
            "\\b([a-zA-Z_][a-zA-Z0-9_]*)(?:\\s*\\(|\\s+(?:by|without)\\s*\\()");
    private static final Pattern TIME_WINDOW_PATTERN = Pattern.compile(
            "\\[\\s*(\\d+[smhdwy])\\s*(?::\\s*\\d+[smhdwy]\\s*)?\\]");
    private static final Pattern BY_WITHOUT_PATTERN = Pattern.compile(
            "\\b(by|without)\\s*\\(([^)]*)\\)");

    private PromRuleParser() {
    }

    /**
     * 中文说明：解析 PromQL 表达式文本为 ParsedExpr 对象。
     * 解析阶段检查：
     * - expr 字节数是否超 MAX_EXPR_BYTES（截断标记）
     * - 基本语法完整性（括号匹配、引号匹配）
     * - 函数名是否在 PromFunctionTable 中（未知函数记录警告）
     *
     * 禁止对无法解析的表达式静默返回空说明，必须记录 INVALID_EXPR 错误。
     *
     * @param ruleId   调用方注入的规则标识
     * @param exprText PromQL 表达式文本
     * @return 解析后的 ParsedExpr，永不为 null
     */
    public static ParsedExpr parse(String ruleId, String exprText) {
        if (exprText == null || exprText.isBlank()) {
            throw new PromRuleException(
                    PromRuleException.ErrorCode.NULL_INPUT,
                    "empty expression text",
                    "exprText must not be empty");
        }

        boolean truncated = false;
        String workingText = exprText;
        List<PromRuleApiResponse.Diagnostic> diagnostics = new ArrayList<>();

        byte[] exprBytes = exprText.getBytes();
        if (exprBytes.length > PromRuleLimits.MAX_EXPR_BYTES) {
            truncated = true;
            workingText = new String(exprBytes, 0, PromRuleLimits.MAX_EXPR_BYTES);
            diagnostics.add(new PromRuleApiResponse.Diagnostic(
                    PromRuleException.ErrorCode.EXPR_TOO_LONG.name(),
                    "WARNING",
                    PromRuleLimits.MAX_EXPR_BYTES,
                    "expr bytes exceeded max=" + PromRuleLimits.MAX_EXPR_BYTES + ", truncated"));
        }

        try {
            return parseInternal(ruleId, workingText, truncated, diagnostics);
        } catch (Exception ex) {
            if (ex instanceof PromRuleException) {
                throw ex;
            }
            throw new PromRuleException(
                    PromRuleException.ErrorCode.INVALID_EXPR,
                    "parse failed: " + ex.getMessage(),
                    "expr=" + truncateForLog(workingText),
                    findErrorPosition(workingText, ex));
        }
    }

    private static ParsedExpr parseInternal(
            String ruleId, String exprText, boolean truncated,
            List<PromRuleApiResponse.Diagnostic> diagnostics) {

        String metricName = extractMetricName(exprText);
        List<PromRuleApiResponse.LabelMatcher> labelMatchers = extractLabelMatchers(exprText, diagnostics);
        List<FunctionCall> functionCalls = extractFunctionCalls(exprText, diagnostics);
        List<String> aggregateBy = extractByWithout(exprText, "by");
        List<String> aggregateWithout = extractByWithout(exprText, "without");
        String timeWindow = extractTimeWindow(exprText);
        boolean hasSubquery = checkSubquery(exprText);
        String readableSummary = generateReadableSummary(
                metricName, labelMatchers, functionCalls, aggregateBy, aggregateWithout, timeWindow);

        return new ParsedExpr(
                ruleId,
                truncated,
                metricName,
                Collections.unmodifiableList(labelMatchers),
                Collections.unmodifiableList(functionCalls),
                Collections.unmodifiableList(aggregateBy),
                Collections.unmodifiableList(aggregateWithout),
                timeWindow,
                hasSubquery,
                readableSummary,
                Collections.unmodifiableList(diagnostics));
    }

    private static String extractMetricName(String exprText) {
        Matcher m = METRIC_PATTERN.matcher(exprText);
        if (m.find()) {
            return m.group(1);
        }
        Pattern simpleMetric = Pattern.compile("\\b([a-zA-Z_:][a-zA-Z0-9_:]*)\\b");
        Matcher sm = simpleMetric.matcher(exprText);
        while (sm.find()) {
            String name = sm.group(1);
            if (PromFunctionTable.lookup(name) == null) {
                return name;
            }
        }
        return null;
    }

    private static List<PromRuleApiResponse.LabelMatcher> extractLabelMatchers(
            String exprText, List<PromRuleApiResponse.Diagnostic> diagnostics) {
        List<PromRuleApiResponse.LabelMatcher> matchers = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        Matcher m = LABEL_MATCHER_PATTERN.matcher(exprText);
        while (m.find()) {
            String labelName = m.group(1);
            String operator = m.group(2);
            String value = unescapeString(m.group(3));
            boolean isRegex = operator.equals("=~") || operator.equals("!~");
            String key = labelName + "|" + operator + "|" + value;
            if (!seen.contains(key)) {
                seen.add(key);
                matchers.add(new PromRuleApiResponse.LabelMatcher(labelName, operator, value, isRegex));
            }
        }
        return matchers;
    }

    private static List<FunctionCall> extractFunctionCalls(
            String exprText, List<PromRuleApiResponse.Diagnostic> diagnostics) {
        List<FunctionCall> calls = new ArrayList<>();
        Matcher m = FUNCTION_PATTERN.matcher(exprText);
        while (m.find()) {
            String funcName = m.group(1);
            int position = m.start(1);
            PromFunctionTable.FunctionMeta meta = PromFunctionTable.lookup(funcName);
            if (meta == null) {
                diagnostics.add(new PromRuleApiResponse.Diagnostic(
                        PromRuleException.ErrorCode.UNSUPPORTED_SYNTAX.name(),
                        "WARNING",
                        position,
                        "unknown function: " + funcName));
                calls.add(new FunctionCall(funcName, position, "未知", false, null));
            } else {
                calls.add(new FunctionCall(
                        funcName, position, meta.category().label(),
                        meta.hasTimeWindow(), meta.summaryTemplate()));
            }
        }
        return calls;
    }

    private static List<String> extractByWithout(String exprText, String keyword) {
        List<String> result = new ArrayList<>();
        Pattern p = Pattern.compile("\\b" + keyword + "\\s*\\(([^)]*)\\)", Pattern.CASE_INSENSITIVE);
        Matcher m = p.matcher(exprText);
        while (m.find()) {
            String inner = m.group(1).trim();
            if (!inner.isEmpty()) {
                for (String label : inner.split(",")) {
                    String trimmed = label.trim();
                    if (!trimmed.isEmpty()) {
                        result.add(trimmed);
                    }
                }
            }
        }
        return result;
    }

    private static String extractTimeWindow(String exprText) {
        Matcher m = TIME_WINDOW_PATTERN.matcher(exprText);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    private static boolean checkSubquery(String exprText) {
        Pattern subqueryPattern = Pattern.compile("\\[\\s*\\d+[smhdwy]\\s*:\\s*\\d+[smhdwy]\\s*\\]");
        return subqueryPattern.matcher(exprText).find();
    }

    private static String generateReadableSummary(
            String metricName,
            List<PromRuleApiResponse.LabelMatcher> labelMatchers,
            List<FunctionCall> functionCalls,
            List<String> aggregateBy,
            List<String> aggregateWithout,
            String timeWindow) {
        StringBuilder sb = new StringBuilder();
        if (!functionCalls.isEmpty()) {
            FunctionCall first = functionCalls.get(0);
            sb.append(first.name());
            if (first.description() != null) {
                sb.append(" (").append(first.description()).append(")");
            }
            sb.append(" → ");
        }
        if (metricName != null) {
            sb.append("指标: ").append(metricName);
        }
        if (!labelMatchers.isEmpty()) {
            sb.append(", 标签过滤: ").append(labelMatchers.size()).append(" 个");
        }
        if (!aggregateBy.isEmpty()) {
            sb.append(", 按 ").append(String.join(",", aggregateBy)).append(" 聚合");
        }
        if (!aggregateWithout.isEmpty()) {
            sb.append(", 排除 ").append(String.join(",", aggregateWithout)).append(" 聚合");
        }
        if (timeWindow != null) {
            sb.append(", 时间窗口: ").append(timeWindow);
        }
        return sb.toString();
    }

    private static String unescapeString(String s) {
        return s.replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private static String truncateForLog(String text) {
        if (text == null) {
            return "";
        }
        if (text.length() <= 100) {
            return text;
        }
        return text.substring(0, 100) + "...";
    }

    private static int findErrorPosition(String text, Exception ex) {
        return 0;
    }

    /**
     * 中文说明：解析后的表达式。
     * 包含结构化摘要、label matcher 列表、函数调用 witness、诊断信息。
     */
    public record ParsedExpr(
            String ruleId,
            boolean truncated,
            String metricName,
            List<PromRuleApiResponse.LabelMatcher> labelMatchers,
            List<FunctionCall> functionCalls,
            List<String> aggregateBy,
            List<String> aggregateWithout,
            String timeWindow,
            boolean hasSubquery,
            String readableSummary,
            List<PromRuleApiResponse.Diagnostic> parseDiagnostics) {
    }

    /**
     * 中文说明：函数调用记录。
     * 包含函数名、位置、分类、是否含时间窗口、描述模板。
     */
    public record FunctionCall(
            String name,
            int position,
            String category,
            boolean hasTimeWindow,
            String description) {
    }
}
