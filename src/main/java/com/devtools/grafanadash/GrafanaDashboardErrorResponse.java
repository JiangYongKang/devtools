package com.devtools.grafanadash;

/**
 * Grafana Dashboard 校验错误响应体。
 * 与其他任务的错误体结构对齐，但字段命名空间隔离（grafana 前缀）。
 *
 * 与 Prometheus 任务差异：
 * - 本任务不包含 queryExecutionId 等执行相关字段
 * - 专注 schema 校验、变量冲突等静态分析错误
 * - 两者错误体结构相似但语义独立，禁止跨包字段含义复用。
 */
public record GrafanaDashboardErrorResponse(
        boolean success,
        String errorCode,
        String message,
        String detail
) {

    /**
     * 中文说明：从异常构造错误响应。
     * 统一错误体格式，便于 CI 统一解析。
     */
    public static GrafanaDashboardErrorResponse of(GrafanaDashboardException ex) {
        return new GrafanaDashboardErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail()
        );
    }
}
