package com.devtools.sqlexplain;

/**
 * SQL 执行计划分析请求。
 * 与任务 018/181 的请求体隔离，不跨包复用字段。
 * 职责边界：本任务仅解析 EXPLAIN 输出文本，不连接真实数据库。
 */
public record SqlExplainApiRequest(
        String planId,
        String planText,
        String dialect,
        String formatHint,
        Integer topN,
        Double deviationThreshold,
        Boolean includeNodeDetails) {

    /**
     * 中文说明：获取方言，默认 AUTO 自动检测。
     * 支持的方言：AUTO / POSTGRES / MYSQL
     */
    public String dialectOrDefault() {
        return dialect == null || dialect.isBlank() ? "AUTO" : dialect.toUpperCase();
    }

    public int topNOrDefault() {
        if (topN == null) {
            return SqlExplainLimits.DEFAULT_TOP_N;
        }
        return Math.min(Math.max(1, topN), SqlExplainLimits.MAX_TOP_N_SLOW_NODES);
    }

    public double deviationThresholdOrDefault() {
        return deviationThreshold == null ? SqlExplainLimits.DEFAULT_DEVIATION_THRESHOLD
                : deviationThreshold;
    }

    public boolean includeNodeDetailsOrDefault() {
        return includeNodeDetails != null && includeNodeDetails;
    }
}
