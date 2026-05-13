package com.devtools.csvimport;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 校验规则快照。
 *
 * <p>反压与背压回调契约：本对象为线程安全的只读快照，加载后不可修改。
 * <p>引用字符转义假设：列名映射按原文字符串匹配，不含转义语义。
 * <p>最坏情况单行长上界：单个快照对象占用随规则数量线性增长。
 *
 * @param snapshotId 快照唯一标识
 * @param version 快照版本
 * @param columnMappings 表头别名映射（CSV 表头名 -> 逻辑列名）
 * @param columnConstraints 单列约束列表
 * @param crossColumnRules 跨列规则列表
 * @param maxViolationsPerRow 每行最大违规条数
 * @param maxTotalViolations 报告最大违规总条数（截断标记）
 * @param shortCircuitOnRowFail 行级短路语义：任一列失败后是否跳过该行后续规则
 */
public record ValidationRuleSnapshot(
        String snapshotId,
        String version,
        Map<String, String> columnMappings,
        List<ColumnConstraint> columnConstraints,
        List<CrossColumnRule> crossColumnRules,
        Integer maxViolationsPerRow,
        Integer maxTotalViolations,
        Boolean shortCircuitOnRowFail
) {
    public static final int DEFAULT_MAX_VIOLATIONS_PER_ROW = 10;
    public static final int DEFAULT_MAX_TOTAL_VIOLATIONS = 1000;

    public ValidationRuleSnapshot {
        if (snapshotId == null || snapshotId.isBlank()) {
            throw new CsvImportException("INVALID_SNAPSHOT", "snapshotId cannot be blank");
        }
        if (columnMappings == null) {
            columnMappings = Collections.emptyMap();
        }
        if (columnConstraints == null) {
            columnConstraints = Collections.emptyList();
        }
        if (crossColumnRules == null) {
            crossColumnRules = Collections.emptyList();
        }
        if (maxViolationsPerRow == null) {
            maxViolationsPerRow = DEFAULT_MAX_VIOLATIONS_PER_ROW;
        }
        if (maxTotalViolations == null) {
            maxTotalViolations = DEFAULT_MAX_TOTAL_VIOLATIONS;
        }
        if (shortCircuitOnRowFail == null) {
            shortCircuitOnRowFail = false;
        }
        columnMappings = Collections.unmodifiableMap(columnMappings);
        columnConstraints = Collections.unmodifiableList(columnConstraints);
        crossColumnRules = Collections.unmodifiableList(crossColumnRules);
    }
}
