package com.devtools.sqlparam;

import java.util.List;

/**
 * SQL 参数化识别 HTTP 请求体（单条）。
 * 与任务 018 SQL 排版字段语义差异：
 *   - 018 使用 sql + dialect + 各种排版选项
 *   - 本任务使用 sql + dialect + analyzeSubquery 开关；两包互不复写字段。
 * 并发批量分析：仅对输入构造只读快照，无副作用，结果顺序稳定。
 */
public record SqlParamApiRequest(
        String sql,
        String dialect,
        Boolean analyzeSubquery) {

    /** 批量请求体。与单条请求共用字段，部分失败时返回 partialFailures。 */
    public record Batch(
            List<SqlParamApiRequest> items) {
    }
}
