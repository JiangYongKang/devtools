package com.devtools.csvimport;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 违规聚合器。
 *
 * <p>反压与背压回调契约：聚合器按流式增量收集违规，支持去重与截断。
 * <p>引用字符转义假设：所有违规记录已按原文保存，不含额外转义。
 * <p>最坏情况单行长上界：内存占用随 maxTotalViolations 线性增长。
 *
 * <p>截断语义：当实际违规数超过 maxTotalViolations 时，
 * 列表仅保留前 maxTotalViolations 条，但 totalViolations 计数为实际总数，
 * violationsTruncated 标记为 true。
 */
public class ViolationAggregator {

    private final int maxViolationsPerRow;
    private final int maxTotalViolations;
    private final List<ViolationItem> violations;
    private final Set<String> dedupKeys;
    private long totalViolations;
    private boolean truncated;

    /**
     * 创建违规聚合器。
     *
     * @param maxViolationsPerRow 每行最大违规条数
     * @param maxTotalViolations 报告最大违规总条数
     */
    public ViolationAggregator(int maxViolationsPerRow, int maxTotalViolations) {
        this.maxViolationsPerRow = maxViolationsPerRow;
        this.maxTotalViolations = maxTotalViolations;
        this.violations = new ArrayList<>();
        this.dedupKeys = new HashSet<>();
        this.totalViolations = 0;
        this.truncated = false;
    }

    /**
     * 添加一条违规记录。
     *
     * <p>去重逻辑：同一物理行 + 同一规则 ID 视为重复，只保留第一条。
     *
     * @param violation 违规记录
     * @return 是否成功添加到列表（未被去重或截断）
     */
    public boolean add(ViolationItem violation) {
        if (violation == null) {
            return false;
        }

        totalViolations++;

        String dedupKey = violation.dedupKey();
        if (dedupKey != null && dedupKeys.contains(dedupKey)) {
            return false;
        }
        if (dedupKey != null) {
            dedupKeys.add(dedupKey);
        }

        if (violations.size() >= maxTotalViolations) {
            truncated = true;
            return false;
        }

        violations.add(violation);
        return true;
    }

    /**
     * 获取聚合后的违规列表。
     *
     * <p>返回列表按添加顺序（即物理行号升序）排列，
     * 相同规则版本与输入字节流下列表顺序确定。
     *
     * @return 不可修改的违规列表
     */
    public List<ViolationItem> getViolations() {
        return List.copyOf(violations);
    }

    /**
     * 获取总违规数（含截断后未列出的）。
     *
     * @return 总违规数
     */
    public long getTotalViolations() {
        return totalViolations;
    }

    /**
     * 检查违规列表是否被截断。
     *
     * @return 是否被截断
     */
    public boolean isTruncated() {
        return truncated;
    }

    /**
     * 获取已收集的违规条数。
     *
     * @return 已收集的条数
     */
    public int size() {
        return violations.size();
    }

    /**
     * 检查是否为空。
     *
     * @return 是否为空
     */
    public boolean isEmpty() {
        return violations.isEmpty();
    }
}
