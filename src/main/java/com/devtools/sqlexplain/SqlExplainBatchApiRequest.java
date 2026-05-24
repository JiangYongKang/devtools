package com.devtools.sqlexplain;

import java.util.List;

/**
 * SQL 执行计划批量分析请求。
 * 支持批量计划与部分失败索引，便于 runbook 与审计对齐。
 */
public record SqlExplainBatchApiRequest(
        List<SqlExplainApiRequest> items) {
}
