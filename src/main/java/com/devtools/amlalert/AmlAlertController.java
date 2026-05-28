package com.devtools.amlalert;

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
 * 反洗钱大额交易识别对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；阈值识别/折算/登记/witness 单源委托 Service。
 *
 * 标记与报送均为登记占位，不连接真实监管报送网关；生产报送联调写在 DOC。
 * 相同交易、规则版本与扫描批次下标记结论、草案状态与 witness 排序确定。
 */
@RestController
@RequestMapping("/api/aml-alert")
public class AmlAlertController {

    private final AmlAlertService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public AmlAlertController(AmlAlertService service) {
        this.service = service;
    }

    /**
     * 中文说明：单交易大额识别与标记登记。
     * throwOnMissingWitness=true 时已达阈值但无 witness 抛 MISSING_REPORT_WITNESS（400）。
     */
    @PostMapping("/scan")
    public ResponseEntity<AmlAlertApiResponse> scan(@RequestBody AmlAlertApiRequest req) {
        if (req == null) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.INVALID_REQUEST,
                    "null request",
                    "req must not be null");
        }
        AmlAlertService.ScanResult r = service.scan(req, true);
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量扫描与登记。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 便于合规与稽核对齐。
     */
    @PostMapping("/scan/batch")
    public ResponseEntity<AmlAlertBatchApiResponse> scanBatch(
            @RequestBody AmlAlertApiRequest.BatchRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new AmlAlertException(
                    AmlAlertException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        AmlAlertService.BatchScanResult br = service.scanBatch(batch.items());
        List<AmlAlertApiResponse> results = new ArrayList<>(br.results().size());
        for (AmlAlertService.ScanResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new AmlAlertBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(AmlAlertException.class)
    public ResponseEntity<AmlAlertErrorResponse> handle(AmlAlertException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case RULE_VERSION_MISMATCH -> HttpStatus.BAD_REQUEST;
            case MISSING_REQUIRED_FIELD -> HttpStatus.BAD_REQUEST;
            case THRESHOLD_RULE_CONFLICT -> HttpStatus.BAD_REQUEST;
            case DUPLICATE_MARKING -> HttpStatus.BAD_REQUEST;
            case MISSING_REPORT_WITNESS -> HttpStatus.BAD_REQUEST;
            case DRAFT_EXPIRED -> HttpStatus.BAD_REQUEST;
            case FIELD_COUNT_EXCEEDED -> HttpStatus.PARTIAL_CONTENT;
            case CURRENCY_CONVERSION_FAILED -> HttpStatus.BAD_REQUEST;
            case BATCH_SIZE_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(AmlAlertErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 单源转换逻辑，禁止在适配层复制。
     */
    private AmlAlertApiResponse toResponse(AmlAlertService.ScanResult r) {
        return new AmlAlertApiResponse(
                r.transactionId(),
                r.thresholdBreached(),
                r.convertedAmount(),
                r.conversionCurrency(),
                r.conversionRate(),
                r.draftStatus(),
                r.draftSubStatus(),
                r.markingType(),
                r.idempotencyKey(),
                r.failureWitnesses(),
                r.duplicateWitnesses(),
                r.ruleVersion(),
                r.algorithmVersion(),
                r.scanBatchId(),
                r.scannedAt(),
                r.fieldCount(),
                r.fieldsTruncated(),
                r.success()
        );
    }
}
