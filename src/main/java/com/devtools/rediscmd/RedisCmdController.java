package com.devtools.rediscmd;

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
 * Redis 命令注释分析对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/注释/高危判定单源委托 Service。
 *
 * 只读文本分析边界声明：
 * - 不连接真实 Redis 实例；
 * - 不执行任何命令；
 * - 仅对输入文本做静态分析。
 *
 * 与任务 052 分布式缓存的端点隔离：
 * - 052 端点路径通常为 /api/cache/*；
 * - 本端点为 /api/redis-cmd/*，无路径重合；
 * - 禁止在调用方组合，本包不引入 052 依赖。
 */
@RestController
@RequestMapping("/api/redis-cmd")
public class RedisCmdController {

    private final RedisCmdService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public RedisCmdController(RedisCmdService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条命令序列分析。
     * failOnHighRisk=true 时若存在被阻断级别高危命令则整体抛 HIGH_RISK_BLOCKED（400）。
     */
    @PostMapping("/annotate")
    public ResponseEntity<RedisCmdApiResponse> annotate(@RequestBody(required = false) RedisCmdApiRequest req) {
        if (req == null) {
            throw new RedisCmdException(
                    RedisCmdException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        if (req.commandText() == null) {
            throw new RedisCmdException(
                    RedisCmdException.ErrorCode.INVALID_FORMAT,
                    "null command text",
                    "commandText must not be null");
        }
        RedisCmdService.AnalysisResult r = service.analyze(
                req.requestId(),
                req.commandText(),
                req.failOnHighRisk(),
                req.blockHighRiskLevels());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量分析。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/annotate/batch")
    public ResponseEntity<RedisCmdBatchApiResponse> annotateBatch(@RequestBody(required = false) RedisCmdBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new RedisCmdException(
                    RedisCmdException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        RedisCmdService.BatchResult br = service.analyzeBatch(batch.items());
        List<RedisCmdApiResponse> results = new ArrayList<>(br.results().size());
        for (RedisCmdService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new RedisCmdBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(RedisCmdException.class)
    public ResponseEntity<RedisCmdErrorResponse> handle(RedisCmdException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_FORMAT -> HttpStatus.BAD_REQUEST;
            case HIGH_RISK_BLOCKED -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case MASKING_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        return ResponseEntity.status(status).body(RedisCmdErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private RedisCmdApiResponse toResponse(RedisCmdService.AnalysisResult r) {
        return new RedisCmdApiResponse(
                r.requestId(),
                r.commandTableVersion(),
                r.totalLines(),
                r.annotatedCount(),
                r.highRiskCount(),
                r.parseFailureCount(),
                r.annotations(),
                r.highRiskWitnesses(),
                r.parseFailures(),
                r.success());
    }

    /**
     * 中文说明：批量请求 DTO。
     * 与批量端点一一对应；items 为待分析的请求列表。
     */
    public record RedisCmdBatchApiRequest(
            List<RedisCmdApiRequest> items) {
    }
}
