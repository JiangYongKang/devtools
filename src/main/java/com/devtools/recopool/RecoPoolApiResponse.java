package com.devtools.recopool;

import java.util.List;

/**
 * 推荐池曝光计数响应体（单条）。
 * 字段覆盖：可曝光标记、剩余配额、去重 witness、超上限说明、版本绑定。
 * 禁止将「未曝光」与「计数失败降级允许」混为同一结果码而不带可信度字段。
 */
public record RecoPoolApiResponse(
        String poolId,
        String dedupKey,
        String userPlaceholder,
        String ruleVersion,
        boolean canExpose,
        int remainingQuota,
        int currentExposure,
        DedupWitness dedupWitness,
        LimitWitness limitWitness,
        String credibility,
        boolean success) {

    /**
     * 中文说明：去重 witness。
     * 记录去重判定的证据：首次曝光时间、冲突键、冲突来源。
     * isDuplicate=true 表示命中去重规则，canExpose 应为 false。
     */
    public record DedupWitness(
            boolean isDuplicate,
            String duplicateKey,
            long firstExposureTimestamp,
            String conflictSource,
            String message) {
    }

    /**
     * 中文说明：超上限 witness。
     * 记录曝光计数超上限的证据：当前计数、上限值、窗口剩余时间。
     * isLimitExceeded=true 表示已达上限，canExpose 应为 false。
     */
    public record LimitWitness(
            boolean isLimitExceeded,
            int currentCount,
            int maxLimit,
            long windowRemainingSeconds,
            String message) {
    }
}
