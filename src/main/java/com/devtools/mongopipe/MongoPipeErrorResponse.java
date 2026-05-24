package com.devtools.mongopipe;

/**
 * MongoDB 聚合管道分析错误响应体。
 * 用于 HTTP 异常处理时返回结构化错误信息，与 DOC 错误体字段对齐。
 *
 * 与任务 183 NoSQL 排版的差异：
 * - 183 错误体包含 syntaxErrorPath；本任务包含 stageIndex。
 * - 两包错误体结构相似但字段语义独立，禁止跨包复写序列化逻辑。
 */
public record MongoPipeErrorResponse(
        String errorCode,
        String message,
        String detail,
        int stageIndex) {

    /**
     * 中文说明：从异常构造错误响应。
     * stageIndex 默认为 -1 表示非特定 stage 的错误。
     */
    public static MongoPipeErrorResponse of(MongoPipeException ex) {
        return new MongoPipeErrorResponse(
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                -1);
    }

    /**
     * 中文说明：带 stageIndex 的错误响应构造。
     * 用于解析阶段已知具体 stage 索引的错误（如第 3 个 stage 字节超限）。
     */
    public static MongoPipeErrorResponse of(MongoPipeException ex, int stageIndex) {
        return new MongoPipeErrorResponse(
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                stageIndex);
    }
}
