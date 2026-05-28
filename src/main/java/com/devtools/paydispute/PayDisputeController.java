package com.devtools.paydispute;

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
 * 支付争议举证材料打包对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；打包/索引/witness/版本绑定单源委托 Service。
 *
 * 禁止在本层复制第二套材料相等语义；材料类型校验与相等性判断由 Service 层单源实现。
 */
@RestController
@RequestMapping("/api/pay-dispute")
public class PayDisputeController {

    private final PayDisputeService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public PayDisputeController(PayDisputeService service) {
        this.service = service;
    }

    /**
     * 中文说明：单争议打包。
     * 哈希占位：materialHash 为 SHA-256 格式占位，仅校验长度不校验内容。
     * 索引截断：indexSummary 取 SHA-256 前 16 字符作为索引摘要截断。
     * 打包幂等键：使用请求传入的 idempotencyKey，相同键返回已有结果。
     * 最坏情况材料数上界：MAX_MATERIALS_PER_DISPUTE = 64，超过直接拒绝。
     *
     * 并发打包同一争议串行化：
     * - 通过 Service 层 ConcurrentHashMap.compute 对同一 disputeId 串行化执行。
     * - 保证清单排序、索引生成与 witness 生成的原子性与顺序性。
     *
     * 部分缺失可提交策略（与 DOC 一致）：
     * - allowPartialSubmission=true 时，存在必选材料缺失仍返回 PARTIAL_PACKAGE 状态。
     * - allowPartialSubmission=false 时，存在必选材料缺失抛 GAP_BLOCKED 异常（400）。
     */
    @PostMapping("/package")
    public ResponseEntity<PayDisputeApiResponse> packageDispute(@RequestBody PayDisputeApiRequest req) {
        if (req == null) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "null request",
                    "req must not be null");
        }
        PayDisputeService.PackageResult r = service.packageDispute(req, false);
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量打包。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     *
     * 并发打包同一争议串行化：
     * - 同 disputeId 的批量条目在 Service 层串行化。
     * - 不同 disputeId 的条目并行处理。
     * - 结果按输入顺序稳定返回。
     */
    @PostMapping("/package/batch")
    public ResponseEntity<PayDisputeBatchApiResponse> packageBatch(@RequestBody PayDisputeBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new PayDisputeException(
                    PayDisputeException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        PayDisputeService.BatchResult br = service.packageBatch(batch.items());
        List<PayDisputeApiResponse> results = new ArrayList<>(br.results().size());
        for (PayDisputeService.PackageResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new PayDisputeBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(PayDisputeException.class)
    public ResponseEntity<PayDisputeErrorResponse> handle(PayDisputeException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case MATERIAL_TYPE_ILLEGAL -> HttpStatus.BAD_REQUEST;
            case GAP_BLOCKED -> HttpStatus.BAD_REQUEST;
            case MATERIAL_UNREACHABLE -> HttpStatus.BAD_REQUEST;
            case VERSION_CONFLICT -> HttpStatus.BAD_REQUEST;
            case INDEX_WRITE_FAILED -> HttpStatus.INTERNAL_SERVER_ERROR;
            case BATCH_SIZE_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case MATERIAL_COUNT_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case METADATA_SIZE_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case IDEMPOTENT_CONFLICT -> HttpStatus.CONFLICT;
        };
        return ResponseEntity.status(status).body(PayDisputeErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 禁止在本层复制第二套材料相等语义或打包逻辑。
     */
    private PayDisputeApiResponse toResponse(PayDisputeService.PackageResult r) {
        return new PayDisputeApiResponse(
                r.disputeId(),
                r.packageBatchId(),
                r.idempotencyKey(),
                r.packageStatus(),
                r.hasGaps(),
                r.packageManifest(),
                r.indexKey(),
                r.indexSummary(),
                r.gapWitnesses(),
                r.unreachableNotes(),
                r.ruleVersion(),
                r.indexVersion(),
                r.indexedAt(),
                r.success());
    }
}
