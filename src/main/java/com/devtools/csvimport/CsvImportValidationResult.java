package com.devtools.csvimport;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * CSV 导入校验结果。
 *
 * <p>反压与背压回调契约：本对象为不可变结果快照，包含校验汇总与截断标记。
 * <p>引用字符转义假设：所有字符串字段已按原文保存。
 * <p>最坏情况单行长上界：单个对象占用随违规列表线性增长。
 *
 * @param snapshotId 使用的规则快照 ID
 * @param snapshotVersion 使用的规则快照版本
 * @param encoding 探测到的编码
 * @param totalPhysicalRows 扫描到的总物理行数（含表头）
 * @param totalLogicalRows 总逻辑数据行数（不含表头）
 * @param validRows 校验通过的行数
 * @param invalidRows 存在违规的行数
 * @param totalViolations 总违规数（含截断后未列出的）
 * @param violations 违规列表（可能被截断）
 * @param violationsTruncated 违规列表是否被截断
 * @param scannedBytes 已扫描字节数
 * @param processingTimeMs 处理耗时（毫秒）
 * @param metadata 额外元数据
 */
public record CsvImportValidationResult(
        String snapshotId,
        String snapshotVersion,
        String encoding,
        long totalPhysicalRows,
        long totalLogicalRows,
        long validRows,
        long invalidRows,
        long totalViolations,
        List<ViolationItem> violations,
        boolean violationsTruncated,
        long scannedBytes,
        long processingTimeMs,
        Map<String, String> metadata
) {
    public CsvImportValidationResult {
        if (violations == null) {
            violations = Collections.emptyList();
        }
        if (metadata == null) {
            metadata = Collections.emptyMap();
        }
        violations = Collections.unmodifiableList(violations);
        metadata = Collections.unmodifiableMap(metadata);
    }

    public boolean allValid() {
        return invalidRows == 0 && totalViolations == 0;
    }
}
