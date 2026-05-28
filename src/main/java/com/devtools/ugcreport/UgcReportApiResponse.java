package com.devtools.ugcreport;

import java.util.List;

/**
 * UGC 举报工单响应体（单条查询/创建/迁移）。
 * 字段覆盖举报分类、下架阶段、SLA 状态、witness 列表、版本绑定。
 * 禁止将「已下架」与「下架处理中」混为同一对外码而不带阶段字段。
 */
public record UgcReportApiResponse(
        String ticketId,
        String reportType,
        String reporterId,
        String targetContentId,
        List<String> evidenceIds,
        String takedownPhase,
        int slaTier,
        long slaRemainingMs,
        boolean slaTimeout,
        long createdAtMs,
        List<WitnessEntry> witnesses,
        String classifyVersion,
        String takedownSmVersion,
        String slaRuleVersion,
        boolean success) {

    /**
     * 中文说明：流转 witness 条目。
     * kind 取值：TRANSITION（阶段迁移）、SLA_TIMEOUT（SLA 超时）、
     * ILLEGAL_TRANSITION（非法跃迁尝试）、DUPLICATE_REPORT（重复举报）、
     * EVIDENCE_MISSING（证据缺失）。
     * 同一工单 witness 按时间升序排列；超过 MAX_WITNESSES 截断最早条目。
     */
    public record WitnessEntry(
            String kind,
            long timestampMs,
            String fromPhase,
            String toPhase,
            String message) {
    }
}
