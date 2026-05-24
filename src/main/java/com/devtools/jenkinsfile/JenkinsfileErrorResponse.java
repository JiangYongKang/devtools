package com.devtools.jenkinsfile;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Jenkinsfile 解析错误响应体。
 * HTTP 错误码与错误码的映射在 Controller 中定义。
 *
 * 字段命名空间与其他任务无复写：
 * - 使用 success/errorCode/message/detail/lineNumber 字段
 */
public record JenkinsfileErrorResponse(
        @JsonProperty("success") boolean success,
        @JsonProperty("errorCode") String errorCode,
        @JsonProperty("message") String message,
        @JsonProperty("detail") String detail,
        @JsonProperty("lineNumber") Integer lineNumber
) {
    /**
     * 中文说明：从异常构造错误响应。
     * 仅做字段搬运，不做语义变更，保持与 Service 层异常信息一致。
     */
    public static JenkinsfileErrorResponse of(JenkinsfileException ex) {
        return new JenkinsfileErrorResponse(
                false,
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail(),
                ex.getLineNumber()
        );
    }
}
