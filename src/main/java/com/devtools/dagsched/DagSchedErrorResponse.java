package com.devtools.dagsched;

/**
 * DAG 调度错误响应体。
 * 错误体结构与其他任务保持一致，便于 on-call 对齐。
 */
public record DagSchedErrorResponse(
        String errorCode,
        String message,
        String detail,
        String dagId) {

    public static DagSchedErrorResponse of(DagSchedException ex, String dagId) {
        return new DagSchedErrorResponse(
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                dagId);
    }
}
