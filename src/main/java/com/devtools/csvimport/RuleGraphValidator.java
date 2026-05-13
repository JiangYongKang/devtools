package com.devtools.csvimport;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 规则图校验器。
 *
 * <p>反压与背压回调契约：本对象为无状态工具类，多线程安全。
 * <p>引用字符转义假设：列名按原文字符串匹配，不含转义语义。
 * <p>最坏情况单行长上界：校验复杂度为 O(V + E)，V 为规则数，E 为依赖边数。
 */
public class RuleGraphValidator {

    private static final String ERROR_CODE_GRAPH_CYCLE = "RULE_GRAPH_CYCLE";
    private static final String ERROR_CODE_INVALID_COLUMN_REF = "INVALID_COLUMN_REFERENCE";
    private static final String ERROR_CODE_DUPLICATE_RULE_ID = "DUPLICATE_RULE_ID";

    /**
     * 校验规则图的合法性。
     *
     * <p>校验内容：
     * <ul>
     *   <li>规则 ID 唯一性</li>
     *   <li>依赖列引用合法性</li>
     *   <li>规则图无环</li>
     * </ul>
     *
     * @param columnConstraints 单列约束列表
     * @param crossColumnRules 跨列规则列表
     * @param availableColumns 可用列名集合（逻辑列名）
     * @return 校验结果
     */
    public GraphValidationResult validate(
            List<ColumnConstraint> columnConstraints,
            List<CrossColumnRule> crossColumnRules,
            Set<String> availableColumns
    ) {
        if (availableColumns == null) {
            availableColumns = new HashSet<>();
        }

        Set<String> ruleIds = new HashSet<>();

        for (ColumnConstraint constraint : columnConstraints) {
            String columnName = constraint.columnName();
            if (!availableColumns.contains(columnName)) {
                return GraphValidationResult.columnRefError(columnName);
            }
        }

        for (CrossColumnRule rule : crossColumnRules) {
            if (!ruleIds.add(rule.ruleId())) {
                return GraphValidationResult.duplicateRuleId(rule.ruleId());
            }

            for (String target : rule.targetColumns()) {
                if (!availableColumns.contains(target)) {
                    return GraphValidationResult.columnRefError(target);
                }
            }

            for (String dep : rule.dependentColumns()) {
                if (!availableColumns.contains(dep)) {
                    return GraphValidationResult.columnRefError(dep);
                }
            }
        }

        List<String> cyclePath = detectCycle(crossColumnRules);
        if (!cyclePath.isEmpty()) {
            return GraphValidationResult.cycle(cyclePath);
        }

        return GraphValidationResult.success();
    }

    private List<String> detectCycle(List<CrossColumnRule> rules) {
        Set<String> visited = new HashSet<>();
        Set<String> recStack = new HashSet<>();
        List<String> cyclePath = new ArrayList<>();

        for (CrossColumnRule rule : rules) {
            if (hasCycle(rule.ruleId(), rules, visited, recStack, cyclePath)) {
                return cyclePath;
            }
        }

        return List.of();
    }

    private boolean hasCycle(
            String ruleId,
            List<CrossColumnRule> rules,
            Set<String> visited,
            Set<String> recStack,
            List<String> cyclePath
    ) {
        if (recStack.contains(ruleId)) {
            cyclePath.add(ruleId);
            return true;
        }
        if (visited.contains(ruleId)) {
            return false;
        }

        visited.add(ruleId);
        recStack.add(ruleId);
        cyclePath.add(ruleId);

        CrossColumnRule currentRule = findRuleById(ruleId, rules);
        if (currentRule != null) {
            for (String depColumn : currentRule.dependentColumns()) {
                String depRuleId = findRuleByTargetColumn(depColumn, rules);
                if (depRuleId != null && hasCycle(depRuleId, rules, visited, recStack, cyclePath)) {
                    return true;
                }
            }
        }

        recStack.remove(ruleId);
        cyclePath.remove(cyclePath.size() - 1);
        return false;
    }

    private CrossColumnRule findRuleById(String ruleId, List<CrossColumnRule> rules) {
        for (CrossColumnRule rule : rules) {
            if (ruleId.equals(rule.ruleId())) {
                return rule;
            }
        }
        return null;
    }

    private String findRuleByTargetColumn(String column, List<CrossColumnRule> rules) {
        for (CrossColumnRule rule : rules) {
            if (rule.targetColumns().contains(column)) {
                return rule.ruleId();
            }
        }
        return null;
    }

    /**
     * 规则图校验结果。
     */
    public record GraphValidationResult(boolean valid, String errorCode, String errorMessage, List<String> cyclePath) {
        public static GraphValidationResult success() {
            return new GraphValidationResult(true, null, null, List.of());
        }

        public static GraphValidationResult cycle(List<String> cyclePath) {
            return new GraphValidationResult(false, ERROR_CODE_GRAPH_CYCLE,
                    "Rule graph contains cycle: " + cyclePath, cyclePath);
        }

        public static GraphValidationResult columnRefError(String columnName) {
            return new GraphValidationResult(false, ERROR_CODE_INVALID_COLUMN_REF,
                    "Invalid column reference: " + columnName, List.of());
        }

        public static GraphValidationResult duplicateRuleId(String ruleId) {
            return new GraphValidationResult(false, ERROR_CODE_DUPLICATE_RULE_ID,
                    "Duplicate rule id: " + ruleId, List.of());
        }

        public String getErrorCode() {
            return errorCode;
        }
    }
}
