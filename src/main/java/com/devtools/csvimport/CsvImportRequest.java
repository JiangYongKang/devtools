package com.devtools.csvimport;

import java.util.List;
import java.util.Map;

/**
 * CSV 导入校验请求。
 *
 * <p>反压与背压回调契约：请求对象为一次性使用，流式处理时仅保留必要元数据。
 * <p>引用字符转义假设：csvContent 按指定编码或探测编码解码，字符串内双引号按 RFC 4180 转义。
 * <p>最坏情况单行长上界：maxRows * maxColumns * maxCellBytes 为理论上限，但实际按流式分块处理。
 *
 * @param snapshotId 规则快照 ID
 * @param snapshotVersion 规则快照版本（可空，为空时使用最新版本）
 * @param csvContent CSV 内容字节数组（与 csvBase64 二选一）
 * @param csvBase64 CSV 内容 Base64 编码（与 csvContent 二选一）
 * @param encoding 指定编码（可空，为空时自动探测）
 * @param encodingProbeBytes 编码探测字节数（默认 8192）
 * @param headerRowNumber 表头行号（从 1 开始，默认 1）
 * @param maxRows 最大扫描行数（默认 10000）
 * @param maxColumns 最大列数（默认 500）
 * @param maxCellBytes 单单元格最大字节数（默认 65536）
 * @param maxInputBytes 最大输入字节数（默认 5MB）
 * @param columnConstraints 单列约束（与 snapshot 二选一，用于一次性校验）
 * @param crossColumnRules 跨列规则（与 snapshot 二选一）
 * @param columnMappings 表头别名映射
 * @param delimiter 分隔符（默认逗号）
 * @param quoteChar 引号字符（默认双引号）
 * @param partialSuccess 是否启用部分成功策略
 * @param maxViolationsPerRow 每行最大违规条数（默认 10）
 * @param maxTotalViolations 报告最大违规总条数（默认 1000）
 * @param shortCircuitOnRowFail 行级短路语义：任一列失败后是否跳过该行后续规则（默认 false）
 */
public record CsvImportRequest(
        String snapshotId,
        String snapshotVersion,
        byte[] csvContent,
        String csvBase64,
        String encoding,
        Integer encodingProbeBytes,
        Integer headerRowNumber,
        Integer maxRows,
        Integer maxColumns,
        Integer maxCellBytes,
        Integer maxInputBytes,
        List<ColumnConstraint> columnConstraints,
        List<CrossColumnRule> crossColumnRules,
        Map<String, String> columnMappings,
        Character delimiter,
        Character quoteChar,
        Boolean partialSuccess,
        Integer maxViolationsPerRow,
        Integer maxTotalViolations,
        Boolean shortCircuitOnRowFail
) {
    public static final int DEFAULT_ENCODING_PROBE_BYTES = 8192;
    public static final int DEFAULT_HEADER_ROW_NUMBER = 1;
    public static final int DEFAULT_MAX_ROWS = 10000;
    public static final int DEFAULT_MAX_COLUMNS = 500;
    public static final int DEFAULT_MAX_CELL_BYTES = 65536;
    public static final int DEFAULT_MAX_INPUT_BYTES = 5 * 1024 * 1024;
}
