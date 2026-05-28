package com.devtools.walletlimit;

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
 * 钱包限额频控对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；
 * 限额评估、冻结标记、窗口计数、witness 聚合单源委托 Service。
 *
 * 不连接真实银行通道，操作数据由调用方注入占位；生产 Redis 集群联调写在 DOC。
 * 相同账户、规则版本与操作类型下剩余额度、冻结态与 witness 排序确定。
 * 已冻结账户禁止静默放行，必须返回阻断 witness。
 */
@RestController
@RequestMapping("/api/wallet-limit")
public class WalletLimitController {

    private final WalletLimitService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public WalletLimitController(WalletLimitService service) {
        this.service = service;
    }

    /**
     * 中文说明：单账户限额评估。
     * throwOnLimitExceeded=true 时超限/冻结抛对应错误码，便于调用方快速分支处理。
     * 充值与提现差异：充值限额更宽松（次数/金额更高），提现更严格且触发冻结时 TTL 更长。
     */
    @PostMapping("/evaluate")
    public ResponseEntity<WalletLimitApiResponse> evaluate(@RequestBody WalletLimitApiRequest req) {
        if (req == null) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "null request",
                    "req must not be null");
        }
        List<WalletLimitApiRequest.LimitDimension> dimensions = req.dimensions();
        if (dimensions == null || dimensions.isEmpty()) {
            dimensions = service.getDefaultDimensions(req.operationType());
        }
        WalletLimitService.EvaluationResult r = service.evaluate(
                req.accountId(), req.operationType(), req.amount(),
                req.ruleVersion(), dimensions, true, true);
        return ResponseEntity.ok(toResponse(r, req.requestId()));
    }

    /**
     * 中文说明：批量限额评估。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 便于风控与客服对齐。
     */
    @PostMapping("/evaluate/batch")
    public ResponseEntity<WalletLimitBatchApiResponse> evaluateBatch(
            @RequestBody WalletLimitApiRequest.BatchRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new WalletLimitException(
                    WalletLimitException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        WalletLimitService.BatchEvaluationResult br = service.evaluateBatch(batch.items());
        List<WalletLimitApiResponse> results = new ArrayList<>(br.results().size());
        for (int i = 0; i < br.results().size(); i++) {
            WalletLimitService.EvaluationResult r = br.results().get(i);
            if (r == null) {
                results.add(null);
            } else {
                String requestId = null;
                if (batch.items().get(i) != null) {
                    requestId = batch.items().get(i).requestId();
                }
                results.add(toResponse(r, requestId));
            }
        }
        return ResponseEntity.ok(new WalletLimitBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(WalletLimitException.class)
    public ResponseEntity<WalletLimitErrorResponse> handle(WalletLimitException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case RULE_VERSION_MISMATCH -> HttpStatus.BAD_REQUEST;
            case LIMIT_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case ACCOUNT_FROZEN -> HttpStatus.BAD_REQUEST;
            case DIMENSION_MISSING -> HttpStatus.BAD_REQUEST;
            case CARRIER_FAILED -> HttpStatus.SERVICE_UNAVAILABLE;
            case WINDOW_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case FREEZE_TTL_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case BATCH_SIZE_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(WalletLimitErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 单源转换逻辑，禁止在适配层复制。
     */
    private WalletLimitApiResponse toResponse(WalletLimitService.EvaluationResult r, String requestId) {
        return new WalletLimitApiResponse(
                r.accountId(),
                r.operationType(),
                r.allowed(),
                r.frozen(),
                r.credibility(),
                r.dimensionResults(),
                r.witnesses(),
                r.unfreezeCondition(),
                r.ruleVersion(),
                r.algorithmVersion(),
                requestId,
                r.evaluatedAt(),
                r.success());
    }
}
