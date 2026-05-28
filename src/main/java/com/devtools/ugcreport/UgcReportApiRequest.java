package com.devtools.ugcreport;

import java.util.List;

/**
 * UGC 举报工单 HTTP 请求体（外部门面）。
 * 与其他任务包的字段语义独立，互不复写。
 */
public record UgcReportApiRequest(
        String reporterId,
        String targetContentId,
        String reportType,
        List<String> evidenceIds,
        String ruleVersion) {
}
