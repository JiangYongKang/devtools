package com.devtools.ansiblepb;

/**
 * Ansible Playbook 摘要错误响应体。
 * 与 DOC 错误体字段表一一对应，用于异常转换。
 *
 * 错误体示例：
 * {
 *   "code": "INCLUDE_LOOP",
 *   "message": "include 循环检测",
 *   "detail": "file: tasks/a.yml -> tasks/b.yml -> tasks/a.yml"
 * }
 */
public record AnsiblePbErrorResponse(
        String code,
        String message,
        String detail) {

    public static AnsiblePbErrorResponse of(AnsiblePbException ex) {
        return new AnsiblePbErrorResponse(
                ex.getErrorCode().name(),
                ex.getMessage(),
                ex.getDetail());
    }
}
