package com.devtools.payhealthprobe;

import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 支付渠道健康探针对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；聚合/档位/witness/建议单源委托 Service。
 *
 * 探针数据由调用方注入占位，不连接真实 Prometheus 或 APM；生产监控联调写在 DOC。
 * 相同渠道集合、窗口与规则版本下健康档位、聚合摘要与 witness 排序确定。
 */
@RestController
@RequestMapping("/api/pay-health-probe")
public class PayHealthProbeController {

    private final PayHealthProbeService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public PayHealthProbeController(PayHealthProbeService service) {
        this.service = service;
    }

    /**
     * 中文说明：单渠道健康聚合。
     * throwOnAllFailed=true 时全探针失效抛 ALL_PROBES_FAILED（400）。
     */
    @PostMapping("/aggregate")
    public ResponseEntity<PayHealthProbeApiResponse> aggregate(@RequestBody PayHealthProbeApiRequest req) {
        if (req == null) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.INVALID_REQUEST,
                    "null request",
                    "req must not be null");
        }
        PayHealthProbeService.AggregationResult r = service.aggregate(
                req.channelId(), req.ruleVersion(), req.probes(), true);
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量聚合。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 便于值班与发布闸门对齐。
     */
    @PostMapping("/aggregate/batch")
    public ResponseEntity<PayHealthProbeBatchApiResponse> aggregateBatch(
            @RequestBody PayHealthProbeApiRequest.BatchRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new PayHealthProbeException(
                    PayHealthProbeException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        PayHealthProbeService.BatchAggregationResult br = service.aggregateBatch(batch.items());
        List<PayHealthProbeApiResponse> results = new ArrayList<>(br.results().size());
        for (PayHealthProbeService.AggregationResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new PayHealthProbeBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(PayHealthProbeException.class)
    public ResponseEntity<PayHealthProbeErrorResponse> handle(PayHealthProbeException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case RULE_VERSION_MISMATCH -> HttpStatus.BAD_REQUEST;
            case ALL_PROBES_FAILED -> HttpStatus.BAD_REQUEST;
            case WINDOW_INSUFFICIENT -> HttpStatus.BAD_REQUEST;
            case THRESHOLD_BREACHED -> HttpStatus.BAD_REQUEST;
            case AGGREGATION_TRUNCATED -> HttpStatus.PARTIAL_CONTENT;
            case BATCH_SIZE_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(PayHealthProbeErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 单源转换逻辑，禁止在适配层复制。
     */
    private PayHealthProbeApiResponse toResponse(PayHealthProbeService.AggregationResult r) {
        return new PayHealthProbeApiResponse(
                r.channelId(),
                r.healthLevel(),
                r.completionRatio(),
                r.latencySummary(),
                r.errorRateSummary(),
                r.failureWitnesses(),
                r.degradationSuggestions(),
                r.ruleVersion(),
                r.algorithmVersion(),
                r.windowMinutes(),
                r.totalSamples(),
                r.availableProbeCount(),
                r.totalProbeCount(),
                r.truncated(),
                r.success());
    }
}
