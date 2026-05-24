package com.devtools.tfdiag;

/**
 * Terraform/HCL 依赖图分析异常。
 * 错误码单源定义，Controller 负责映射到 HTTP 状态码。
 *
 * 静态图分析边界声明：
 * - 不执行 terraform plan；
 * - 仅对输入文本做静态引用分析。
 */
public class TfDiagException extends RuntimeException {

    /**
     * 中文说明：错误码枚举。
     * INVALID_FORMAT：HCL 语法或格式错误；
     * SIZE_REJECTED：体量超限（resource 数、文件大小、批量数）；
     * CYCLE_DETECTED：检测到循环依赖；
     * UNRESOLVED_REFERENCE：存在未解析引用；
     * PARSE_FAILURE：解析失败（禁止静默省略，计入诊断计数）。
     */
    public enum ErrorCode {
        INVALID_FORMAT,
        SIZE_REJECTED,
        CYCLE_DETECTED,
        UNRESOLVED_REFERENCE,
        PARSE_FAILURE
    }

    private final ErrorCode errorCode;
    private final String detail;

    /** 中文说明：构造异常，包含错误码、用户消息与技术细节。 */
    public TfDiagException(ErrorCode errorCode, String message, String detail) {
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
}
