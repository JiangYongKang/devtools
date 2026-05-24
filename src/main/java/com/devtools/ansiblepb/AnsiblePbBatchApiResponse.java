package com.devtools.ansiblepb;

import java.util.List;

/**
 * Ansible Playbook 批量摘要响应体。
 * results 与请求 items 等长，失败项以 null 占位。
 * partialFailures 给出 (index, code, message)，便于定位失败文件。
 * 整体 success=true 当且仅当无失败项。
 */
public record AnsiblePbBatchApiResponse(
        List<AnsiblePbApiResponse> results,
        List<BatchFailure> partialFailures) {

    /**
     * 中文说明：批量部分失败条目。
     * index 为请求 items 中的索引位置，从 0 开始。
     */
    public record BatchFailure(
            int index,
            String code,
            String message) {
    }
}
