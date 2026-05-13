package com.devtools.csvimport;

import java.util.List;
import java.util.Map;

/**
 * 跨列规则执行器。
 *
 * <p>反压与背压回调契约：本对象为无状态工具类，多线程安全。
 * <p>引用字符转义假设：expression 按内置简单表达式语法解析，不含 CSV 转义语义。
 * <p>最坏情况单行长上界：表达式解析复杂度为 O(n)，n 为表达式长度。
 */
public class CrossColumnRuleExecutor {

    /**
     * 执行跨列规则校验。
     *
     * @param rule 跨列规则定义
     * @param rowData 行数据（列名 -> 值）
     * @return 校验结果
     */
    public CrossColumnExecutionResult execute(CrossColumnRule rule, Map<String, String> rowData) {
        if (rule == null) {
            return CrossColumnExecutionResult.success();
        }

        String expression = rule.expression();
        if (expression == null || expression.isBlank()) {
            return CrossColumnExecutionResult.success();
        }

        boolean passed = evaluateExpression(expression, rowData);

        if (passed) {
            return CrossColumnExecutionResult.success();
        }

        String message = rule.message();
        if (message == null) {
            message = "Cross-column rule violation: " + rule.ruleId();
        }

        return CrossColumnExecutionResult.failed(
                rule.errorCode(),
                message,
                rule.params()
        );
    }

    private boolean evaluateExpression(String expression, Map<String, String> rowData) {
        String trimmed = expression.trim();

        if (trimmed.startsWith("(") && trimmed.endsWith(")")) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }

        if (trimmed.startsWith("NOT ")) {
            return !evaluateExpression(trimmed.substring(4).trim(), rowData);
        }

        int andIdx = findTopLevelOperator(trimmed, " AND ");
        if (andIdx >= 0) {
            String left = trimmed.substring(0, andIdx).trim();
            String right = trimmed.substring(andIdx + 5).trim();
            return evaluateExpression(left, rowData) && evaluateExpression(right, rowData);
        }

        int orIdx = findTopLevelOperator(trimmed, " OR ");
        if (orIdx >= 0) {
            String left = trimmed.substring(0, orIdx).trim();
            String right = trimmed.substring(orIdx + 4).trim();
            return evaluateExpression(left, rowData) || evaluateExpression(right, rowData);
        }

        return evaluateComparison(trimmed, rowData);
    }

    private int findTopLevelOperator(String expr, String operator) {
        int parenDepth = 0;
        int i = 0;
        while (i < expr.length()) {
            if (expr.charAt(i) == '(') {
                parenDepth++;
            } else if (expr.charAt(i) == ')') {
                parenDepth--;
            } else if (parenDepth == 0 && expr.startsWith(operator, i)) {
                return i;
            }
            i++;
        }
        return -1;
    }

    private boolean evaluateComparison(String comparison, Map<String, String> rowData) {
        comparison = comparison.trim();

        String[] operators = {" IS NOT NULL", " IS NULL", " != ", " <> ", " = ", " >= ", " <= ", " > ", " < "};
        for (String op : operators) {
            int idx = comparison.indexOf(op);
            if (idx >= 0) {
                String left = comparison.substring(0, idx).trim();
                String right = comparison.substring(idx + op.length()).trim();
                return executeComparison(left, op, right, rowData);
            }
        }

        return true;
    }

    private boolean executeComparison(String left, String operator, String right, Map<String, String> rowData) {
        String leftValue = resolveValue(left, rowData);
        String rightValue = resolveValue(right, rowData);

        return switch (operator.trim()) {
            case "IS NULL" -> leftValue == null || leftValue.isBlank();
            case "IS NOT NULL" -> leftValue != null && !leftValue.isBlank();
            case "=", "==" -> safeEquals(leftValue, rightValue);
            case "!=", "<>" -> !safeEquals(leftValue, rightValue);
            case ">" -> compareNumbers(leftValue, rightValue) > 0;
            case "<" -> compareNumbers(leftValue, rightValue) < 0;
            case ">=" -> compareNumbers(leftValue, rightValue) >= 0;
            case "<=" -> compareNumbers(leftValue, rightValue) <= 0;
            default -> true;
        };
    }

    private String resolveValue(String token, Map<String, String> rowData) {
        if (token == null) {
            return null;
        }
        String trimmed = token.trim();
        if (trimmed.startsWith("'") && trimmed.endsWith("'") && trimmed.length() >= 2) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length() >= 2) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        if (trimmed.equals("NULL") || trimmed.equals("null")) {
            return null;
        }
        if (rowData.containsKey(trimmed)) {
            return rowData.get(trimmed);
        }
        return trimmed;
    }

    private boolean safeEquals(String a, String b) {
        if (a == null) {
            return b == null;
        }
        return a.equals(b);
    }

    private int compareNumbers(String a, String b) {
        try {
            double numA = Double.parseDouble(a);
            double numB = Double.parseDouble(b);
            return Double.compare(numA, numB);
        } catch (NumberFormatException e) {
            if (a == null) a = "";
            if (b == null) b = "";
            return a.compareTo(b);
        }
    }

    /**
     * 跨列规则执行结果。
     */
    public record CrossColumnExecutionResult(
            boolean passed,
            String errorCode,
            String message,
            Map<String, String> params
    ) {
        public static CrossColumnExecutionResult success() {
            return new CrossColumnExecutionResult(true, null, null, null);
        }

        public static CrossColumnExecutionResult failed(
                String errorCode,
                String message,
                Map<String, String> params
        ) {
            return new CrossColumnExecutionResult(false, errorCode, message, params);
        }
    }
}
