package com.devtools.sqlexplain;

import java.util.List;
import java.util.Map;

/**
 * SQL 执行计划分析响应。
 * 包含：节点类型分布、Seq Scan 警告、最大 cost/actual time 节点 witness、Top-N 慢节点。
 * 禁止将 JSON 计划与文本计划混解析而不给格式标记。
 */
public record SqlExplainApiResponse(
        String planId,
        String dialectTableVersion,
        String detectedDialect,
        String detectedFormat,
        int totalNodes,
        int maxDepth,
        boolean isTruncated,
        boolean isAnalyzed,
        Map<String, Integer> nodeTypeDistribution,
        List<SeqScanWarning> seqScanWarnings,
        CostWitness maxCostWitness,
        TimeWitness maxTimeWitness,
        List<SlowNode> topSlowNodes,
        List<DeviationWarning> deviationWarnings,
        List<String> highlights,
        List<PlanNodeDetail> nodeDetails,
        boolean success) {

    /**
     * 中文说明：全表扫描警告。
     * 标记 Seq Scan 节点，便于 runbook 与审计对齐。
     */
    public record SeqScanWarning(
            int nodeId,
            String nodeType,
            String tableName,
            Double costTotal,
            Long estimatedRows,
            Double actualTimeTotal) {
    }

    /**
     * 中文说明：最大 cost 节点见证。
     * 相同计划文本与选项下排序确定。
     */
    public record CostWitness(
            int nodeId,
            String nodeType,
            String tableName,
            Double costStart,
            Double costTotal,
            Long estimatedRows) {
    }

    /**
     * 中文说明：最大 actual time 节点见证。
     * 仅 EXPLAIN ANALYZE 时有值。
     */
    public record TimeWitness(
            int nodeId,
            String nodeType,
            String tableName,
            Double actualTimeFirst,
            Double actualTimeTotal,
            Long actualRows,
            Integer loops) {
    }

    /**
     * 中文说明：Top-N 慢节点。
     * 按 actual time total 降序排序，无 actual time 时按 cost total 降序。
     */
    public record SlowNode(
            int nodeId,
            String nodeType,
            String tableName,
            Double costTotal,
            Double actualTimeTotal,
            Long estimatedRows,
            Long actualRows,
            Double rowsDeviationRatio,
            int rank) {
    }

    /**
     * 中文说明：行数估计偏差警告。
     * actual / estimate 超过阈值时触发。
     */
    public record DeviationWarning(
            int nodeId,
            String nodeType,
            String tableName,
            Long estimatedRows,
            Long actualRows,
            Double deviationRatio) {
    }

    /**
     * 中文说明：节点详情（可选返回）。
     * includeNodeDetails=true 时返回完整节点列表。
     */
    public record PlanNodeDetail(
            int nodeId,
            int indentLevel,
            String nodeType,
            String tableName,
            String indexName,
            Double costStart,
            Double costTotal,
            Long estimatedRows,
            Integer estimatedWidth,
            Double actualTimeFirst,
            Double actualTimeTotal,
            Long actualRows,
            Integer loops,
            boolean isSeqScan,
            boolean isIndexScan) {
    }
}
