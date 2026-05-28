package com.devtools.recopool;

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
 * 推荐池曝光计数对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；去重/计数/窗口管理/批量单源委托 Service。
 *
 * 与其他任务的差异已在 DOC 重申：
 * - 本 Controller 专注推荐池去重与曝光计数，不涉及 ABAC 策略或 RBAC 权限。
 * - 去重键相等语义仅在 Service 层实现，Controller 不做语义判断，禁止复制第二套。
 * - 调用方若需其他能力，应访问各自包的端点。
 */
@RestController
@RequestMapping("/api/reco-pool")
public class RecoPoolController {

    private final RecoPoolService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public RecoPoolController(RecoPoolService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条曝光预检与计数。
     * incrementExposure=true 时执行曝光计数递增；false 仅做预检不修改状态。
     * 超上限时返回 200 但 canExpose=false，含 limitWitness；不抛出异常以区分于参数错误。
     */
    @PostMapping("/check")
    public ResponseEntity<RecoPoolApiResponse> check(@RequestBody(required = false) RecoPoolApiRequest req) {
        if (req == null) {
            throw new RecoPoolException(
                    RecoPoolException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        RecoPoolService.ExposureResult r = service.checkAndCount(
                req.poolId(), req.dedupKey(), req.userPlaceholder(),
                req.ruleVersion(), req.incrementExposure());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量曝光预检与计数。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message, credibility)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/check/batch")
    public ResponseEntity<RecoPoolBatchApiResponse> checkBatch(
            @RequestBody(required = false) RecoPoolApiRequest.BatchRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new RecoPoolException(
                    RecoPoolException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        RecoPoolService.BatchResult br = service.checkAndCountBatch(batch.items());
        List<RecoPoolApiResponse> results = new ArrayList<>(br.results().size());
        for (RecoPoolService.ExposureResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new RecoPoolBatchApiResponse(
                results, br.partialFailures(), br.success()));
    }

    @ExceptionHandler(RecoPoolException.class)
    public ResponseEntity<RecoPoolErrorResponse> handle(RecoPoolException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_DEDUP_KEY -> HttpStatus.BAD_REQUEST;
            case EXPOSURE_LIMIT_EXCEEDED -> HttpStatus.TOO_MANY_REQUESTS;
            case DEDUP_CONFLICT -> HttpStatus.CONFLICT;
            case VERSION_MISMATCH -> HttpStatus.BAD_REQUEST;
            case REDIS_SIMULATED_FAILURE -> HttpStatus.SERVICE_UNAVAILABLE;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case INVALID_FORMAT -> HttpStatus.BAD_REQUEST;
            case POOL_CAPACITY_EXCEEDED -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(RecoPoolErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 去重键相等语义仅在 Service 层实现，此处仅字段映射。
     */
    private RecoPoolApiResponse toResponse(RecoPoolService.ExposureResult r) {
        return new RecoPoolApiResponse(
                r.poolId(),
                r.dedupKey(),
                r.userPlaceholder(),
                r.ruleVersion(),
                r.canExpose(),
                r.remainingQuota(),
                r.currentExposure(),
                r.dedupWitness(),
                r.limitWitness(),
                r.credibility(),
                r.success());
    }
}
