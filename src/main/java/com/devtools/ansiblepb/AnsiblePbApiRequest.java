package com.devtools.ansiblepb;

import java.util.List;

/**
 * Ansible Playbook 摘要 HTTP 请求体（单文件）。
 * 包含 playbookId 用于审计追踪、playbookYaml 为 YAML 文本。
 * failOnError=true 时若存在 ERROR 级别诊断则整体抛出异常（400）。
 *
 * include/import 策略说明：
 * - 本服务不访问外部文件系统，所有 include 内容需通过 includedFiles 传入
 * - fileRef 与 includedFiles 的 key 对应，如 "tasks/a.yml"
 * - 未在 includedFiles 中声明的 include 记录为 INCLUDE_MISSING 警告
 */
public record AnsiblePbApiRequest(
        String playbookId,
        String playbookYaml,
        boolean failOnError,
        List<IncludedFile> includedFiles) {

    /**
     * 中文说明：包含的外部文件。
     * fileRef 为 include/import 语句中引用的文件路径（如 "tasks/main.yml"）。
     * fileContent 为对应 YAML 内容。
     */
    public record IncludedFile(
            String fileRef,
            String fileContent) {
    }
}

/**
 * 批量请求体。
 * 与单条请求共用字段；批量部分失败时返回 partialFailures。
 */
record AnsiblePbBatchApiRequest(
        List<AnsiblePbApiRequest> items) {
}
