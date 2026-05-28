package com.devtools.payhealthprobe;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

/**
 * 支付渠道健康探针核心服务。
 * 职责单源：探针聚合、档位判定、失效 witness、降级建议、版本绑定。
 * 禁止在 Controller 或适配层复制第二套渠道健康比较语义。
 *
 * 并发聚合语义：只读窗口快照，不做写操作，不做持久化；
 * 相同渠道集合、窗口与规则版本下健康档位、聚合摘要与 witness 排序确定。
 */
@Service
public class PayHealthProbeService {

    /**
     * 中文说明：单渠道健康聚合入口。
     * 聚合窗口：固定 AGGREGATION_WINDOW_MINUTES 分钟，窗口样本不足时返回 completionRatio。
     * 阈值迟滞占位：当前版本无迟滞，直接按阈值判定；生产环境可添加迟滞避免抖动。
     * witness 截断：超过 MAX_WITNESSES 时按严重级别降序 + 时间升序截断最早条目。
     * 最坏情况探针数上界：MAX_CHANNELS * MAX_PROBES_PER_CHANNEL，批量聚合时受此约束。
     *
     * @param channelId 渠道标识
     * @param ruleVersion 规则版本号，版本冲突时抛 RULE_VERSION_MISMATCH
     * @param probes 探针样本列表，由调用方注入占位
     * @param throwOnAllFailed true 时全探针失效抛异常，false 时返回带 witness 的结果
     * @return 聚合结果（永不为 null）
     */
    public AggregationResult aggregate(String channelId, String ruleVersion,
            List<PayHealthProbeApiRequest.ProbeSample> probes, boolean throwOnAllFailed) {
        validateRequest(channelId, ruleVersion, probes);

        List<PayHealthProbeApiRequest.ProbeSample> validProbes = validateAndTruncateProbes(probes);
        boolean truncated = validProbes.size() < probes.size();

        long totalSamples = validProbes.stream().mapToLong(PayHealthProbeApiRequest.ProbeSample::sampleCount).sum();
        int availableProbeCount = (int) validProbes.stream()
                .filter(PayHealthProbeApiRequest.ProbeSample::probeAvailable).count();
        int totalProbeCount = validProbes.size();

        double completionRatio;
        if (totalSamples >= PayHealthProbeLimits.MIN_SAMPLES_PER_WINDOW) {
            completionRatio = 1.0;
        } else {
            completionRatio = (double) totalSamples / PayHealthProbeLimits.MIN_SAMPLES_PER_WINDOW;
        }
        boolean windowInsufficient = totalSamples < PayHealthProbeLimits.MIN_SAMPLES_PER_WINDOW;

        List<PayHealthProbeApiResponse.FailureWitness> witnesses = collectFailureWitnesses(channelId, validProbes);
        witnesses = truncateWitnesses(witnesses);

        boolean allProbesFailed = availableProbeCount == 0 && !validProbes.isEmpty();
        if (allProbesFailed && throwOnAllFailed) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.ALL_PROBES_FAILED,
                    "all probes failed for channel",
                    "channelId=" + channelId + ", probeCount=" + validProbes.size());
        }

        PayHealthProbeApiResponse.LatencySummary latencySummary = computeLatencySummary(validProbes);
        PayHealthProbeApiResponse.ErrorRateSummary errorRateSummary = computeErrorRateSummary(validProbes);

        String healthLevel = determineHealthLevel(
                windowInsufficient, allProbesFailed, errorRateSummary, latencySummary, validProbes);

        List<PayHealthProbeApiResponse.DegradationSuggestion> suggestions = generateDegradationSuggestions(
                healthLevel, errorRateSummary, latencySummary, witnesses);

        boolean success = "HEALTHY".equals(healthLevel) || "DEGRADED".equals(healthLevel);
        return new AggregationResult(
                channelId,
                healthLevel,
                completionRatio,
                latencySummary,
                errorRateSummary,
                Collections.unmodifiableList(witnesses),
                Collections.unmodifiableList(suggestions),
                PayHealthProbeLimits.HEALTH_RULE_VERSION,
                PayHealthProbeLimits.AGGREGATION_ALGORITHM_VERSION,
                PayHealthProbeLimits.AGGREGATION_WINDOW_MINUTES,
                totalSamples,
                availableProbeCount,
                totalProbeCount,
                truncated,
                success);
    }

    /**
     * 中文说明：批量聚合。
     * 对每个请求独立调用 aggregate；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读窗口快照，不做写操作，结果顺序稳定与输入一致。
     */
    public BatchAggregationResult aggregateBatch(List<PayHealthProbeApiRequest> items) {
        if (items == null) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > PayHealthProbeLimits.MAX_BATCH_ITEMS) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.BATCH_SIZE_EXCEEDED,
                    "batch too large",
                    "max=" + PayHealthProbeLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        if (items.size() > PayHealthProbeLimits.MAX_CHANNELS) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.INVALID_REQUEST,
                    "channels exceed limit",
                    "maxChannels=" + PayHealthProbeLimits.MAX_CHANNELS + ", actual=" + items.size());
        }
        List<AggregationResult> results = new ArrayList<>(items.size());
        List<PayHealthProbeBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            PayHealthProbeApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new PayHealthProbeBatchApiResponse.BatchFailure(
                        i,
                        PayHealthProbeException.ErrorCode.INVALID_REQUEST.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(aggregate(r.channelId(), r.ruleVersion(), r.probes(), false));
            } catch (PayHealthProbeException ex) {
                results.add(null);
                failures.add(new PayHealthProbeBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchAggregationResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    // ------- 内部方法 -------

    /**
     * 中文说明：请求基础校验。
     * 校验 channelId 长度、ruleVersion 匹配、probes 非空。
     */
    private void validateRequest(String channelId, String ruleVersion,
            List<PayHealthProbeApiRequest.ProbeSample> probes) {
        if (channelId == null || channelId.isEmpty()) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.INVALID_REQUEST,
                    "missing channelId",
                    "channelId must not be empty");
        }
        if (channelId.length() > PayHealthProbeLimits.MAX_CHANNEL_ID_LEN) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.INVALID_REQUEST,
                    "channelId too long",
                    "max=" + PayHealthProbeLimits.MAX_CHANNEL_ID_LEN + ", actual=" + channelId.length());
        }
        if (ruleVersion == null || ruleVersion.isEmpty()) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.INVALID_REQUEST,
                    "missing ruleVersion",
                    "ruleVersion must not be empty");
        }
        if (!PayHealthProbeLimits.HEALTH_RULE_VERSION.equals(ruleVersion)) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.RULE_VERSION_MISMATCH,
                    "rule version mismatch",
                    "expected=" + PayHealthProbeLimits.HEALTH_RULE_VERSION + ", actual=" + ruleVersion);
        }
        if (probes == null) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.INVALID_REQUEST,
                    "null probes",
                    "probes must not be null");
        }
    }

    /**
     * 中文说明：探针校验与截断。
     * 按探针类型优先级排序，超过 MAX_PROBES_PER_CHANNEL 时截断。
     * 返回有效探针列表，truncated 标记是否截断。
     */
    private List<PayHealthProbeApiRequest.ProbeSample> validateAndTruncateProbes(
            List<PayHealthProbeApiRequest.ProbeSample> probes) {
        List<PayHealthProbeApiRequest.ProbeSample> valid = new ArrayList<>();
        Map<String, Integer> priority = getProbeTypePriority();
        for (PayHealthProbeApiRequest.ProbeSample p : probes) {
            if (p == null) {
                continue;
            }
            if (p.probeType() == null || p.probeType().isEmpty()) {
                continue;
            }
            if (p.probeType().length() > PayHealthProbeLimits.MAX_PROBE_TYPE_LEN) {
                continue;
            }
            valid.add(p);
        }
        valid.sort(Comparator.comparingInt((PayHealthProbeApiRequest.ProbeSample p) ->
                priority.getOrDefault(p.probeType(), Integer.MAX_VALUE))
                .thenComparing(PayHealthProbeApiRequest.ProbeSample::probeType));
        if (valid.size() > PayHealthProbeLimits.MAX_PROBES_PER_CHANNEL) {
            return new ArrayList<>(valid.subList(0, PayHealthProbeLimits.MAX_PROBES_PER_CHANNEL));
        }
        return valid;
    }

    /**
     * 中文说明：探针类型优先级映射。
     * 优先级越低越重要，截断时优先保留。
     * 与 DOC 中探针类型子集锁定一致。
     */
    private Map<String, Integer> getProbeTypePriority() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("PAYMENT_API", 1);
        m.put("REFUND_API", 2);
        m.put("QUERY_API", 3);
        m.put("NOTIFY_CALLBACK", 4);
        m.put("BALANCE_QUERY", 5);
        m.put("HEALTH_PING", 6);
        m.put("DB_CONNECTION", 7);
        m.put("CACHE_HIT", 8);
        return m;
    }

    /**
     * 中文说明：单窗口预期样本数（占位）。
     * 默认假设分钟级样本百万级，用于计算 completionRatio。
     */
    private long getExpectedSamplesPerWindow() {
        return 10000;
    }

    /**
     * 中文说明：收集失效 witness。
     * 对不可用探针、高错误率探针生成 witness。
     * 禁止全探针失效时静默标记健康。
     */
    private List<PayHealthProbeApiResponse.FailureWitness> collectFailureWitnesses(
            String channelId, List<PayHealthProbeApiRequest.ProbeSample> probes) {
        List<PayHealthProbeApiResponse.FailureWitness> witnesses = new ArrayList<>();
        String now = Instant.now().toString();
        for (PayHealthProbeApiRequest.ProbeSample p : probes) {
            if (!p.probeAvailable()) {
                witnesses.add(new PayHealthProbeApiResponse.FailureWitness(
                        "PROBE_UNAVAILABLE",
                        "ERROR",
                        p.probeType(),
                        channelId,
                        "probe unavailable: " + p.probeType(),
                        p.sampleCount(),
                        now));
            }
            if (p.errorRate() >= getErrorRateThresholdCritical()) {
                witnesses.add(new PayHealthProbeApiResponse.FailureWitness(
                        "ERROR_RATE_CRITICAL",
                        "ERROR",
                        p.probeType(),
                        channelId,
                        "error rate critical: " + String.format("%.2f%%", p.errorRate() * 100),
                        p.sampleCount(),
                        now));
            } else if (p.errorRate() >= getErrorRateThresholdWarning()) {
                witnesses.add(new PayHealthProbeApiResponse.FailureWitness(
                        "ERROR_RATE_WARNING",
                        "WARNING",
                        p.probeType(),
                        channelId,
                        "error rate warning: " + String.format("%.2f%%", p.errorRate() * 100),
                        p.sampleCount(),
                        now));
            }
            if (p.latencyP99Ms() >= getLatencyP99ThresholdCritical()) {
                witnesses.add(new PayHealthProbeApiResponse.FailureWitness(
                        "LATENCY_CRITICAL",
                        "ERROR",
                        p.probeType(),
                        channelId,
                        "latency P99 critical: " + String.format("%.0fms", p.latencyP99Ms()),
                        p.sampleCount(),
                        now));
            }
        }
        witnesses.sort(Comparator
                .comparing((PayHealthProbeApiResponse.FailureWitness w) -> severityOrder(w.severity()))
                .thenComparing(w -> getProbeTypePriority().getOrDefault(w.probeType(), Integer.MAX_VALUE)));
        return witnesses;
    }

    private int severityOrder(String severity) {
        return "ERROR".equals(severity) ? 0 : 1;
    }

    /**
     * 中文说明：witness 截断。
     * 超过 MAX_WITNESSES 时保留前 N 条，按排序规则。
     */
    private List<PayHealthProbeApiResponse.FailureWitness> truncateWitnesses(
            List<PayHealthProbeApiResponse.FailureWitness> witnesses) {
        if (witnesses.size() <= PayHealthProbeLimits.MAX_WITNESSES) {
            return witnesses;
        }
        return new ArrayList<>(witnesses.subList(0, PayHealthProbeLimits.MAX_WITNESSES));
    }

    /**
     * 中文说明：计算延迟摘要。
     * 按样本数加权平均，占位实现。
     */
    private PayHealthProbeApiResponse.LatencySummary computeLatencySummary(
            List<PayHealthProbeApiRequest.ProbeSample> probes) {
        if (probes.isEmpty()) {
            return new PayHealthProbeApiResponse.LatencySummary(0, 0, 0, "ms");
        }
        long totalSamples = probes.stream().mapToLong(PayHealthProbeApiRequest.ProbeSample::sampleCount).sum();
        if (totalSamples == 0) {
            totalSamples = 1;
        }
        double weightedP50 = 0;
        double weightedP99 = 0;
        double maxP99 = 0;
        for (PayHealthProbeApiRequest.ProbeSample p : probes) {
            if (!p.probeAvailable()) {
                continue;
            }
            double weight = (double) p.sampleCount() / totalSamples;
            weightedP50 += p.latencyP50Ms() * weight;
            weightedP99 += p.latencyP99Ms() * weight;
            maxP99 = Math.max(maxP99, p.latencyP99Ms());
        }
        return new PayHealthProbeApiResponse.LatencySummary(weightedP50, weightedP99, maxP99, "ms");
    }

    /**
     * 中文说明：计算错误率摘要。
     * 按样本数加权平均，统计失败探针数。
     */
    private PayHealthProbeApiResponse.ErrorRateSummary computeErrorRateSummary(
            List<PayHealthProbeApiRequest.ProbeSample> probes) {
        if (probes.isEmpty()) {
            return new PayHealthProbeApiResponse.ErrorRateSummary(0, 0, 0, "ratio");
        }
        long totalSamples = probes.stream().mapToLong(p -> p.probeAvailable() ? p.sampleCount() : 0).sum();
        if (totalSamples == 0) {
            totalSamples = 1;
        }
        double weightedErrorRate = 0;
        double maxErrorRate = 0;
        int failedProbeCount = 0;
        for (PayHealthProbeApiRequest.ProbeSample p : probes) {
            if (!p.probeAvailable()) {
                failedProbeCount++;
                continue;
            }
            double weight = (double) p.sampleCount() / totalSamples;
            weightedErrorRate += p.errorRate() * weight;
            maxErrorRate = Math.max(maxErrorRate, p.errorRate());
            if (p.errorRate() >= getErrorRateThresholdWarning()) {
                failedProbeCount++;
            }
        }
        return new PayHealthProbeApiResponse.ErrorRateSummary(weightedErrorRate, maxErrorRate, failedProbeCount, "ratio");
    }

    /**
     * 中文说明：档位阈值 - 错误率警告线。
     */
    private double getErrorRateThresholdWarning() {
        return 0.01;
    }

    /**
     * 中文说明：档位阈值 - 错误率临界线。
     */
    private double getErrorRateThresholdCritical() {
        return 0.05;
    }

    /**
     * 中文说明：档位阈值 - P99 延迟临界线（毫秒）。
     */
    private double getLatencyP99ThresholdCritical() {
        return 3000;
    }

    /**
     * 中文说明：健康档位判定。
     * 档位与完成度分离：
     * - HEALTHY：正常
     * - DEGRADED：降级（部分探针失败或阈值越界）
     * - CRITICAL：临界（多探针失败或严重越界）
     * - INDETERMINATE：窗口不足无法判定
     * 禁止将「降级」与「探针不足无法判定」混为同一档位。
     */
    private String determineHealthLevel(boolean windowInsufficient, boolean allProbesFailed,
            PayHealthProbeApiResponse.ErrorRateSummary errorRateSummary,
            PayHealthProbeApiResponse.LatencySummary latencySummary,
            List<PayHealthProbeApiRequest.ProbeSample> probes) {
        if (allProbesFailed) {
            return "CRITICAL";
        }
        if (windowInsufficient) {
            return "INDETERMINATE";
        }
        if (errorRateSummary.weightedErrorRate() >= getErrorRateThresholdCritical()) {
            return "CRITICAL";
        }
        if (latencySummary.maxP99Ms() >= getLatencyP99ThresholdCritical()) {
            return "CRITICAL";
        }
        long errorWitnessCount = probes.stream()
                .filter(p -> p.probeAvailable() && p.errorRate() >= getErrorRateThresholdWarning())
                .count();
        if (errorWitnessCount > 0 || errorRateSummary.weightedErrorRate() >= getErrorRateThresholdWarning()) {
            return "DEGRADED";
        }
        int unavailableCount = (int) probes.stream().filter(p -> !p.probeAvailable()).count();
        if (unavailableCount > 0 && unavailableCount < probes.size()) {
            return "DEGRADED";
        }
        return "HEALTHY";
    }

    /**
     * 中文说明：生成降级建议占位。
     * 是否可自动执行：本版本均为 false，建议仅作参考，不自动执行。
     * 与 DOC 声明一致。
     */
    private List<PayHealthProbeApiResponse.DegradationSuggestion> generateDegradationSuggestions(
            String healthLevel,
            PayHealthProbeApiResponse.ErrorRateSummary errorRateSummary,
            PayHealthProbeApiResponse.LatencySummary latencySummary,
            List<PayHealthProbeApiResponse.FailureWitness> witnesses) {
        List<PayHealthProbeApiResponse.DegradationSuggestion> suggestions = new ArrayList<>();
        int priority = 1;
        if ("CRITICAL".equals(healthLevel)) {
            suggestions.add(new PayHealthProbeApiResponse.DegradationSuggestion(
                    "SUGG_STOP_TRAFFIC",
                    "URGENT",
                    "建议临时切换渠道或停止新交易流入",
                    false,
                    priority++));
            suggestions.add(new PayHealthProbeApiResponse.DegradationSuggestion(
                    "SUGG_INCREASE_RETRY",
                    "HIGH",
                    "建议增加重试次数或延长超时时间",
                    false,
                    priority++));
        } else if ("DEGRADED".equals(healthLevel)) {
            suggestions.add(new PayHealthProbeApiResponse.DegradationSuggestion(
                    "SUGG_MONITOR",
                    "MEDIUM",
                    "建议密切关注渠道健康状态变化",
                    false,
                    priority++));
            suggestions.add(new PayHealthProbeApiResponse.DegradationSuggestion(
                    "SUGG_PREPARE_FAILOVER",
                    "MEDIUM",
                    "建议准备故障切换预案",
                    false,
                    priority++));
        } else if ("INDETERMINATE".equals(healthLevel)) {
            suggestions.add(new PayHealthProbeApiResponse.DegradationSuggestion(
                    "SUGG_COLLECT_MORE_DATA",
                    "LOW",
                    "窗口样本不足，建议等待更多样本采集",
                    false,
                    priority++));
        }
        return suggestions;
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：单渠道聚合结果。
     * 与 PayHealthProbeApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record AggregationResult(
            String channelId,
            String healthLevel,
            double completionRatio,
            PayHealthProbeApiResponse.LatencySummary latencySummary,
            PayHealthProbeApiResponse.ErrorRateSummary errorRateSummary,
            List<PayHealthProbeApiResponse.FailureWitness> failureWitnesses,
            List<PayHealthProbeApiResponse.DegradationSuggestion> degradationSuggestions,
            String ruleVersion,
            String algorithmVersion,
            int windowMinutes,
            long totalSamples,
            int availableProbeCount,
            int totalProbeCount,
            boolean truncated,
            boolean success
    ) {
    }

    /**
     * 中文说明：批量聚合结果。
     * 与 PayHealthProbeBatchApiResponse 一一对应。
     */
    public record BatchAggregationResult(
            List<AggregationResult> results,
            List<PayHealthProbeBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
