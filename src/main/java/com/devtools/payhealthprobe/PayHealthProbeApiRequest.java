package com.devtools.payhealthprobe;

import java.util.List;

/**
 * 支付渠道健康探针聚合请求 DTO。
 * 探针数据由调用方注入占位，不连接真实 Prometheus 或 APM。
 * 版本字段用于规则版本冲突检测。
 */
public record PayHealthProbeApiRequest(
        String channelId,
        String ruleVersion,
        List<ProbeSample> probes,
        String aggregationBatchId
) {

    /**
     * 中文说明：单探针样本。
     * 调用方注入占位，生产环境替换为真实监控数据。
     * probeType 须为 DOC 声明的类型子集。
     */
    public record ProbeSample(
            String probeType,
            long sampleCount,
            double latencyP50Ms,
            double latencyP99Ms,
            double errorRate,
            boolean probeAvailable
    ) {
    }

    /**
     * 中文说明：批量聚合请求。
     * 支持部分失败，失败项通过 partialFailures 返回索引与错误信息。
     */
    public record BatchRequest(
            List<PayHealthProbeApiRequest> items
    ) {
    }
}
