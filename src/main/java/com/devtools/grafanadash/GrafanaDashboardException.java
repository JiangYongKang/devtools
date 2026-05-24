package com.devtools.grafanadash;

/**
 * Grafana Dashboard 校验异常。
 * 职责：封装所有校验失败场景，包含错误码、错误消息、详细信息。
 *
 * 与 Prometheus 任务的错误码命名空间隔离：
 * - Prometheus 使用 PROM_ 前缀
 * - 本任务使用 GRAFANA_ 前缀（在错误枚举名称中体现）
 * - 禁止跨包复用错误码语义。
 */
public class GrafanaDashboardException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：构造异常。
     * errorCode 为强类型枚举，detail 用于调试，不会直接暴露给最终用户。
     */
    public GrafanaDashboardException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }

    /**
     * 中文说明：错误码枚举。
     * 与 DOC 中错误码表一一对应，禁止随意增减。
     *
     * 与其他任务的职责边界：
     * - 不包含 datasource 连通性探测错误（本任务不连接 Grafana API）
     * - 不包含 PromQL 语法错误（由 Prometheus 任务负责）
     */
    public enum ErrorCode {
        INVALID_JSON,
        SCHEMA_VALIDATION_FAILED,
        VARIABLE_CONFLICT,
        SIZE_REJECTED,
        UNSUPPORTED_PANEL_TYPE
    }
}
