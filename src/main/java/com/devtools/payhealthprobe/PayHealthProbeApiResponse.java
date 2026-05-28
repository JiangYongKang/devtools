package com.devtools.payhealthprobe;

import java.util.List;

/**
 * 支付渠道健康探针聚合响应 DTO。
 * 包含档位判定、摘要聚合、失效 witness、降级建议与版本绑定。
 * 健康档位与完成度字段分离，禁止将「降级」与「探针不足无法判定」混为同一档位。
 */
public record PayHealthProbeApiResponse(
        String channelId,
        String healthLevel,
        double completionRatio,
        LatencySummary latencySummary,
        ErrorRateSummary errorRateSummary,
        List<FailureWitness> failureWitnesses,
        List<DegradationSuggestion> degradationSuggestions,
        String ruleVersion,
        String algorithmVersion,
        int windowMinutes,
        long totalSamples,
        int availableProbeCount,
        int totalProbeCount,
        boolean truncated,
        boolean success
) {

    /**
     * 中文说明：延迟摘要占位。
     * 按加权平均计算，生产环境替换为真实监控聚合算法。
     */
    public record LatencySummary(
            double avgP50Ms,
            double avgP99Ms,
            double maxP99Ms,
            String unit
    ) {
    }

    /**
     * 中文说明：错误率摘要占位。
     * 按样本数加权计算，阈值越界时触发档位降级。
     */
    public record ErrorRateSummary(
            double weightedErrorRate,
            double maxErrorRate,
            int failedProbeCount,
            String unit
    ) {
    }

    /**
     * 中文说明：失效 witness。
     * 探针全部失效时必须返回，禁止静默标记健康。
     * 排序规则：严重级别降序 + 探针类型优先级升序。
     */
    public record FailureWitness(
            String kind,
            String severity,
            String probeType,
            String channelId,
            String message,
            long sampleCount,
            String detectedAt
    ) {
    }

    /**
     * 中文说明：降级建议占位。
     * 是否可自动执行须在注释与 DOC 一致：本版本建议仅作参考，不自动执行。
     */
    public record DegradationSuggestion(
            String suggestionId,
            String level,
            String content,
            boolean autoExecutable,
            int priority
    ) {
    }
}
