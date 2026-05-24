package com.devtools.flinksql;

import java.util.List;

/**
 * Flink SQL 窗口语义分析响应体（单条）。
 * 字段覆盖窗口注释骨架、时间属性占位、水线/迟到字段摘要、诊断列表。
 * warning 与 error 分离，严重级别通过 severity 字段区分，禁止混为同一输出而不带级别。
 * 与任务 018 SQL 排版、189 Spark SQL 的响应字段独立，不跨包复写对方语义。
 */
public record FlinkSqlApiResponse(
        String sqlId,
        String flinkVersion,
        String windowRulesVersion,
        String timeAttributeRulesVersion,
        int windowCount,
        List<WindowAnnotationSkeleton> windowAnnotations,
        List<TimeAttributePlaceholder> timeAttributePlaceholders,
        List<WatermarkPlaceholder> watermarkPlaceholders,
        List<Diagnostic> diagnostics,
        boolean truncated,
        boolean success) {

    /**
     * 中文说明：窗口注释骨架。
     * windowKind 取值 GROUP_WINDOW 或 OVER_WINDOW。
     * windowFunction 取值 TUMBLE/HOP/SESSION/CUMULATE/UNKNOWN/PLACEHOLDER。
     */
    public record WindowAnnotationSkeleton(
            int startLine,
            int endLine,
            int startColumn,
            int endColumn,
            String windowKind,
            String windowFunction,
            String timeAttributeName,
            String windowSize,
            String slideInterval,
            String sessionGap,
            String annotationText) {
    }

    /**
     * 中文说明：时间属性占位说明。
     * attributeType 取值 PROC_TIME 或 EVENT_TIME 或 UNDECLARED。
     * 未声明时间属性的窗口在 diagnostics 中产生 MISSING_TIME_ATTRIBUTE warning，
     * 禁止静默生成看似完整的语义注释。
     */
    public record TimeAttributePlaceholder(
            String attributeName,
            String attributeType,
            String declarationLocation,
            String placeholderNote) {
    }

    /**
     * 中文说明：水线/迟到占位字段摘要。
     * watermarkStrategy 为占位文本，真实语义不连接 JobManager 不推断。
     */
    public record WatermarkPlaceholder(
            String attributeName,
            String watermarkStrategy,
            String allowedLateness,
            String placeholderNote) {
    }

    /**
     * 中文说明：通用诊断条目。
     * code 用于与 DOC 错误体字段对齐；severity 取值 WARNING 或 ERROR。
     */
    public record Diagnostic(
            String code,
            String severity,
            String message,
            int line,
            int column) {
    }
}

/**
 * 批量响应体。
 * results 与请求 items 等长；失败项以 null 占位，partialFailures 给出 (index, code, message)。
 */
record FlinkSqlBatchApiResponse(
        List<FlinkSqlApiResponse> results,
        List<BatchFailure> partialFailures) {

    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}

/**
 * 错误响应体。
 * 与 DOC 中错误体字段表对齐。
 */
record FlinkSqlErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail) {

    static FlinkSqlErrorResponse of(FlinkSqlException ex) {
        return new FlinkSqlErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
