package com.devtools.payhealthprobe.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.payhealthprobe.PayHealthProbeApiRequest;
import com.devtools.payhealthprobe.PayHealthProbeException;
import com.devtools.payhealthprobe.PayHealthProbeLimits;
import com.devtools.payhealthprobe.PayHealthProbeService;

/**
 * 支付渠道健康探针核心服务单测。
 * 覆盖：健康聚合、失效 witness、窗口不足、阈值越界、版本冲突、批量部分失败。
 * 禁止使用 @DisplayName。
 * 与其他任务差异在注释中重申，不得跨包调用。
 */
class PayHealthProbeServiceTest {

    private final PayHealthProbeService service = new PayHealthProbeService();

    /** 中文说明：典型健康场景，所有探针正常，验证 HEALTHY 档位与空 witness。 */
    @Test
    void testHealthyAggregation() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 5000, 50, 100, 0.001, true));
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "REFUND_API", 2000, 60, 120, 0.002, true));
        PayHealthProbeService.AggregationResult r = service.aggregate(
                "CHANNEL_A", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        assertEquals("CHANNEL_A", r.channelId());
        assertEquals("HEALTHY", r.healthLevel());
        assertEquals(1.0, r.completionRatio(), 0.01);
        assertTrue(r.success());
        assertTrue(r.failureWitnesses().isEmpty());
        assertTrue(r.degradationSuggestions().isEmpty());
    }

    /** 中文说明：全探针失效，throwOnAllFailed=true 时抛 ALL_PROBES_FAILED 异常。 */
    @Test
    void testAllProbesFailedThrows() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 0, 0, 0, 0, false));
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "REFUND_API", 0, 0, 0, 0, false));
        PayHealthProbeException ex = assertThrows(PayHealthProbeException.class,
                () -> service.aggregate("CHANNEL_B", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, true));
        assertEquals(PayHealthProbeException.ErrorCode.ALL_PROBES_FAILED, ex.getErrorCode());
    }

    /** 中文说明：全探针失效，throwOnAllFailed=false 时返回 CRITICAL 档位与失效 witness。 */
    @Test
    void testAllProbesFailedReturnsCritical() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 0, 0, 0, 0, false));
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "REFUND_API", 0, 0, 0, 0, false));
        PayHealthProbeService.AggregationResult r = service.aggregate(
                "CHANNEL_C", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        assertEquals("CRITICAL", r.healthLevel());
        assertFalse(r.success());
        assertFalse(r.failureWitnesses().isEmpty());
        assertTrue(r.failureWitnesses().stream()
                .allMatch(w -> "PROBE_UNAVAILABLE".equals(w.kind())));
    }

    /** 中文说明：窗口样本不足，验证 INDETERMINATE 档位与 completionRatio 小于 1.0。 */
    @Test
    void testWindowInsufficientReturnsIndeterminate() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 5, 50, 100, 0.001, true));
        PayHealthProbeService.AggregationResult r = service.aggregate(
                "CHANNEL_D", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        assertEquals("INDETERMINATE", r.healthLevel());
        assertTrue(r.completionRatio() < 1.0);
        assertFalse(r.success());
        assertFalse(r.degradationSuggestions().isEmpty());
    }

    /** 中文说明：错误率越界触发 WARNING 档位，验证 DEGRADED 档位与 witness。 */
    @Test
    void testErrorRateWarningReturnsDegraded() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 5000, 50, 100, 0.02, true));
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "REFUND_API", 2000, 60, 120, 0.001, true));
        PayHealthProbeService.AggregationResult r = service.aggregate(
                "CHANNEL_E", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        assertEquals("DEGRADED", r.healthLevel());
        assertTrue(r.success());
        assertTrue(r.failureWitnesses().stream()
                .anyMatch(w -> "ERROR_RATE_WARNING".equals(w.kind())));
    }

    /** 中文说明：错误率临界越界，验证 CRITICAL 档位。 */
    @Test
    void testErrorRateCriticalReturnsCritical() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 5000, 50, 100, 0.06, true));
        PayHealthProbeService.AggregationResult r = service.aggregate(
                "CHANNEL_F", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        assertEquals("CRITICAL", r.healthLevel());
        assertFalse(r.success());
        assertTrue(r.failureWitnesses().stream()
                .anyMatch(w -> "ERROR_RATE_CRITICAL".equals(w.kind())));
    }

    /** 中文说明：延迟 P99 临界越界，验证 CRITICAL 档位。 */
    @Test
    void testLatencyCriticalReturnsCritical() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 5000, 50, 4000, 0.001, true));
        PayHealthProbeService.AggregationResult r = service.aggregate(
                "CHANNEL_G", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        assertEquals("CRITICAL", r.healthLevel());
        assertFalse(r.success());
        assertTrue(r.failureWitnesses().stream()
                .anyMatch(w -> "LATENCY_CRITICAL".equals(w.kind())));
    }

    /** 中文说明：规则版本不匹配，抛 RULE_VERSION_MISMATCH 异常。 */
    @Test
    void testRuleVersionMismatchThrows() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 5000, 50, 100, 0.001, true));
        PayHealthProbeException ex = assertThrows(PayHealthProbeException.class,
                () -> service.aggregate("CHANNEL_H", "wrong-version", probes, false));
        assertEquals(PayHealthProbeException.ErrorCode.RULE_VERSION_MISMATCH, ex.getErrorCode());
    }

    /** 中文说明：部分探针不可用，验证 DEGRADED 档位。 */
    @Test
    void testPartialProbeUnavailableReturnsDegraded() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 5000, 50, 100, 0.001, true));
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "REFUND_API", 0, 0, 0, 0, false));
        PayHealthProbeService.AggregationResult r = service.aggregate(
                "CHANNEL_I", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        assertEquals("DEGRADED", r.healthLevel());
        assertTrue(r.success());
        assertEquals(1, r.availableProbeCount());
        assertEquals(2, r.totalProbeCount());
    }

    /** 中文说明：批量聚合部分失败，验证 partialFailures 可索引。 */
    @Test
    void testBatchPartialFailureIndexed() {
        List<PayHealthProbeApiRequest> items = new ArrayList<>();
        items.add(new PayHealthProbeApiRequest(
                "CHANNEL_OK",
                PayHealthProbeLimits.HEALTH_RULE_VERSION,
                List.of(new PayHealthProbeApiRequest.ProbeSample(
                        "PAYMENT_API", 5000, 50, 100, 0.001, true)),
                "BATCH_001"));
        items.add(new PayHealthProbeApiRequest(
                "CHANNEL_BAD_VERSION",
                "wrong-version",
                List.of(),
                "BATCH_001"));
        items.add(null);
        PayHealthProbeService.BatchAggregationResult br = service.aggregateBatch(items);
        assertEquals(3, br.results().size());
        assertNotNull(br.results().get(0));
        assertNull(br.results().get(1));
        assertNull(br.results().get(2));
        assertEquals(2, br.partialFailures().size());
        assertEquals(1, br.partialFailures().get(0).index());
        assertEquals(2, br.partialFailures().get(1).index());
        assertEquals("RULE_VERSION_MISMATCH", br.partialFailures().get(0).errorCode());
        assertEquals("INVALID_REQUEST", br.partialFailures().get(1).errorCode());
    }

    /** 中文说明：批量条数超限，抛 BATCH_SIZE_EXCEEDED 异常。 */
    @Test
    void testBatchSizeExceededThrows() {
        List<PayHealthProbeApiRequest> items = new ArrayList<>();
        for (int i = 0; i <= PayHealthProbeLimits.MAX_BATCH_ITEMS; i++) {
            items.add(new PayHealthProbeApiRequest(
                    "CH" + i,
                    PayHealthProbeLimits.HEALTH_RULE_VERSION,
                    List.of(),
                    "BATCH_002"));
        }
        PayHealthProbeException ex = assertThrows(PayHealthProbeException.class,
                () -> service.aggregateBatch(items));
        assertEquals(PayHealthProbeException.ErrorCode.BATCH_SIZE_EXCEEDED, ex.getErrorCode());
    }

    /** 中文说明：探针数超过单渠道上限，验证 truncated 标记。 */
    @Test
    void testProbesTruncated() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        for (int i = 0; i <= PayHealthProbeLimits.MAX_PROBES_PER_CHANNEL + 5; i++) {
            probes.add(new PayHealthProbeApiRequest.ProbeSample(
                    "PROBE_" + i, 100, 50, 100, 0.001, true));
        }
        PayHealthProbeService.AggregationResult r = service.aggregate(
                "CHANNEL_J", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        assertTrue(r.truncated());
        assertEquals(PayHealthProbeLimits.MAX_PROBES_PER_CHANNEL, r.totalProbeCount());
    }

    /** 中文说明：相同输入档位与 witness 排序确定，验证幂等性。 */
    @Test
    void testAggregationDeterministic() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "REFUND_API", 2000, 60, 120, 0.02, true));
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 5000, 50, 100, 0.06, true));
        PayHealthProbeService.AggregationResult r1 = service.aggregate(
                "CHANNEL_K", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        PayHealthProbeService.AggregationResult r2 = service.aggregate(
                "CHANNEL_K", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        assertEquals(r1.healthLevel(), r2.healthLevel());
        assertEquals(r1.failureWitnesses().size(), r2.failureWitnesses().size());
        for (int i = 0; i < r1.failureWitnesses().size(); i++) {
            assertEquals(r1.failureWitnesses().get(i).kind(),
                    r2.failureWitnesses().get(i).kind());
            assertEquals(r1.failureWitnesses().get(i).severity(),
                    r2.failureWitnesses().get(i).severity());
        }
    }

    /** 中文说明：降级建议占位，CRITICAL 档位含 URGENT 建议且 autoExecutable 为 false。 */
    @Test
    void testDegradationSuggestionsAutoExecutableFalse() {
        List<PayHealthProbeApiRequest.ProbeSample> probes = new ArrayList<>();
        probes.add(new PayHealthProbeApiRequest.ProbeSample(
                "PAYMENT_API", 5000, 50, 100, 0.06, true));
        PayHealthProbeService.AggregationResult r = service.aggregate(
                "CHANNEL_L", PayHealthProbeLimits.HEALTH_RULE_VERSION, probes, false);
        assertEquals("CRITICAL", r.healthLevel());
        assertFalse(r.degradationSuggestions().isEmpty());
        assertTrue(r.degradationSuggestions().stream()
                .allMatch(s -> !s.autoExecutable()));
        assertTrue(r.degradationSuggestions().stream()
                .anyMatch(s -> "URGENT".equals(s.level())));
    }
}
