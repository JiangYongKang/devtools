package com.devtools.tfdiag;

import java.util.Set;

/**
 * Terraform/HCL 依赖图分析请求体。
 * 单文件分析入口，包含 HCL 内容与分析选项。
 *
 * 静态图分析边界声明：
 * - 不执行 terraform plan；
 * - 仅对输入文本做静态引用分析。
 */
public record TfDiagApiRequest(
        String requestId,
        String hclContent,
        boolean failOnCycle,
        boolean failOnUnresolved,
        boolean exportDot,
        Set<String> includeModulePrefixes) {
}
