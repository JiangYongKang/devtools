package com.devtools.tfdiag;

/**
 * Terraform/HCL 依赖图分析错误响应体。
 * 与 TfDiagException 一一对应，Controller 负责转换。
 *
 * 静态图分析边界声明：
 * - 不执行 terraform plan；
 * - 仅对输入文本做静态引用分析。
 */
public record TfDiagErrorResponse(
        String errorCode,
        String message,
        String detail) {

    /** 中文说明：从异常构造错误响应。 */
    public static TfDiagErrorResponse of(TfDiagException ex) {
        return new TfDiagErrorResponse(
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
