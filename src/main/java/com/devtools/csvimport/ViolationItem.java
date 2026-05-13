package com.devtools.csvimport;

import java.util.Map;

/**
 * 单条违规记录。
 *
 * <p>反压与背压回调契约：本对象为不可变值对象，可被安全序列化。
 * <p>引用字符转义假设：所有字符串字段已按原文保存，不含额外转义。
 * <p>最坏情况单行长上界：单个对象占用约 1KB 以内。
 *
 * @param physicalRowNumber 物理行号（从 1 开始，与 CSV 原始行对应）
 * @param logicalRowIndex 逻辑行索引（从 0 开始，数据行索引）
 * @param columnName 违规列名（逻辑列名）
 * @param originalHeader 原始表头名
 * @param ruleId 触发违规的规则 ID
 * @param errorCode 错误码
 * @param message 错误消息
 * @param cellValue 触发违规的单元格值（截断版本）
 * @param dedupKey 去重键（同一物理行 + 规则 ID 唯一）
 * @param params 消息参数
 */
public record ViolationItem(
        long physicalRowNumber,
        long logicalRowIndex,
        String columnName,
        String originalHeader,
        String ruleId,
        String errorCode,
        String message,
        String cellValue,
        String dedupKey,
        Map<String, String> params
) {
    public static String buildDedupKey(long physicalRowNumber, String ruleId) {
        return physicalRowNumber + ":" + ruleId;
    }
}
