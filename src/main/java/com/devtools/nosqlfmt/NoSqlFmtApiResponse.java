package com.devtools.nosqlfmt;

import java.util.List;

/**
 * NoSQL 查询 DSL 格式化响应体（单条）。
 * 字段覆盖格式化文本、语法错误路径、未知运算符警告与深度拒绝原因。
 * warning 与 error 分离，严重级别通过 severity 字段区分，禁止混为同一输出而不带级别。
 *
 * 与任务 185 Mongo 聚合管道的差异：
 * - 185 输出 stage 摘要、字段引用闭合检测；本任务输出排版后的 JSON、键路径稳定排序、语法级诊断。
 * - 185 关注 pipeline 语义正确性；本任务关注 DSL 文本可读性与格式一致性。
 * - 两包禁止跨包复写 JSON 排版规则。
 */
public record NoSqlFmtApiResponse(
        String queryId,
        String dslVersion,
        String operatorTableVersion,
        int maxNestingDepth,
        int totalKeyCount,
        String formattedText,
        List<Diagnostic> diagnostics,
        boolean success) {

    /**
     * 中文说明：诊断条目。
     * severity 取值 ERROR（阻断发布）或 WARNING（提示不阻断）。
     * code 与 DOC 错误体字段对齐，用于机读自动化。
     */
    public record Diagnostic(
            String code,
            String severity,
            String path,
            String message) {
    }
}

/**
 * 批量响应体。
 * results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 * 整体 success=true 当且仅当无失败项。
 */
record NoSqlFmtBatchApiResponse(
        List<NoSqlFmtApiResponse> results,
        List<BatchFailure> partialFailures,
        boolean success) {

    /**
     * 中文说明：批量部分失败记录。
     * 记录失败项的索引、错误码与消息，便于 PR 闸门定位。
     */
    public record BatchFailure(
            int index,
            String code,
            String message) {
    }
}
