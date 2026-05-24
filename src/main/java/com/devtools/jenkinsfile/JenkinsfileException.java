package com.devtools.jenkinsfile;

/**
 * Jenkinsfile 解析服务统一异常。
 * 错误码枚举覆盖：
 * - PARSE_FAILURE：Groovy/Jenkins DSL 语法错误或未闭合大括号
 * - PARALLEL_DEPTH_EXCEEDED：parallel 嵌套深度超出 DOC 锁定上界
 * - SIZE_REJECTED：Jenkinsfile 字节数、stage 数、批量条数超出 DOC 锁定上界
 * - STAGE_COUNT_EXCEEDED：stage 总数超出最大限制
 *
 * 与其他任务差异：
 * - 错误码命名空间独立，禁止跨包复写错误码含义。
 */
public class JenkinsfileException extends RuntimeException {

    public enum ErrorCode {
        PARSE_FAILURE,
        PARALLEL_DEPTH_EXCEEDED,
        SIZE_REJECTED,
        STAGE_COUNT_EXCEEDED
    }

    private final ErrorCode errorCode;
    private final String detail;
    private final Integer lineNumber;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射。
     * lineNumber 用于定位 parse 失败行号，无行号时为 null。
     * 草稿 disclaimer：本解析器不连接 Jenkins 控制器，不含凭据与 secret 真值。
     */
    public JenkinsfileException(ErrorCode errorCode, String message, String detail, Integer lineNumber) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
        this.lineNumber = lineNumber;
    }

    public JenkinsfileException(ErrorCode errorCode, String message, String detail) {
        this(errorCode, message, detail, null);
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }

    public Integer getLineNumber() {
        return lineNumber;
    }
}
