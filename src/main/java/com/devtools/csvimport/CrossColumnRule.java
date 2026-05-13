package com.devtools.csvimport;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 跨列规则定义。
 *
 * <p>反压与背压回调契约：本对象为不可变快照，规则图校验通过后可被多线程安全读取。
 * <p>引用字符转义假设：expression 字段按规则解释器语法处理，不含 CSV 转义语义。
 * <p>最坏情况单行长上界：单个对象占用约 512 字节以内。
 *
 * @param ruleId 规则唯一标识
 * @param targetColumns 目标列名列表（映射后的逻辑列名）
 * @param dependentColumns 依赖列名列表（用于规则图拓扑排序）
 * @param expression 规则表达式（用于跨列校验）
 * @param errorCode 错误码
 * @param message 自定义错误消息
 * @param params 消息参数
 * @param priority 优先级（越小越先执行）
 * @param failFast 该列失败后是否短路后续同列规则
 */
public record CrossColumnRule(
        String ruleId,
        List<String> targetColumns,
        List<String> dependentColumns,
        String expression,
        String errorCode,
        String message,
        Map<String, String> params,
        Integer priority,
        Boolean failFast
) {
    public CrossColumnRule {
        if (ruleId == null || ruleId.isBlank()) {
            throw new CsvImportException("INVALID_RULE", "ruleId cannot be blank");
        }
        if (targetColumns == null || targetColumns.isEmpty()) {
            throw new CsvImportException("INVALID_RULE", "targetColumns cannot be empty");
        }
        if (errorCode == null || errorCode.isBlank()) {
            errorCode = "CROSS_COLUMN_VIOLATION";
        }
        if (dependentColumns == null) {
            dependentColumns = Collections.emptyList();
        }
        if (params == null) {
            params = Collections.emptyMap();
        }
        if (priority == null) {
            priority = 100;
        }
        if (failFast == null) {
            failFast = false;
        }
    }
}
