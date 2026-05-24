package com.devtools.tfdiag;

import java.util.List;

/**
 * Terraform/HCL 依赖图批量分析响应体。
 * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
 *
 * 静态图分析边界声明：
 * - 不执行 terraform plan；
 * - 仅对输入文本做静态引用分析。
 */
public record TfDiagBatchApiResponse(
        List<TfDiagApiResponse> results,
        List<BatchFailure> partialFailures) {

    /**
     * 中文说明：批量失败记录。
     * index: 失败项在批量中的索引；
     * errorCode: 错误码；
     * message: 错误消息。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }
}
