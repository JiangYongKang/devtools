package com.devtools.topicpage;

import java.util.List;

/**
 * 专题页面编排 HTTP 请求体（外部门面）。
 * 与其他任务字段语义差异：
 * - 本任务使用 layoutText（JSON 编排占位）、failOnCycle 开关与草稿登记字段。
 * - 与其他任务包字段互不复写。
 */
public record TopicPageApiRequest(
        String topicId,
        String layoutText,
        boolean failOnCycle,
        String idempotencyKey,
        String ruleVersion) {
}

/**
 * 批量请求体。
 * 与单条请求共用字段；批量部分失败时返回 partialFailureIndexes。
 */
record TopicPageBatchApiRequest(
        List<TopicPageApiRequest> items) {
}
