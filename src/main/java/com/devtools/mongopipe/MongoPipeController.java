package com.devtools.mongopipe;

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
 * MongoDB 聚合管道分析对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/摘要/引用检测/批量单源委托 Service。
 *
 * 与任务 183 NoSQL 排版的差异已在 DOC 重申：
 * - 183 端点 /api/nosql-fmt/format，接受 queryText + prettyOptions。
 * - 本 Controller 端点 /api/mongo-pipe/analyze，接受 pipelineJson。
 * - 两包禁止跨包复写，调用方应访问各自端点。
 *
 * 与任务 079 全文检索的差异：079 端点 /api/text-search，本任务命名空间独立。
 */
@RestController
@RequestMapping("/api/mongo-pipe")
public class MongoPipeController {

    private final MongoPipeService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public MongoPipeController(MongoPipeService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 pipeline 分析。
     * failOnError=true 时若存在 error 级别诊断则整体抛出异常（400）。
     */
    @PostMapping("/analyze")
    public ResponseEntity<MongoPipeApiResponse> analyze(@RequestBody MongoPipeApiRequest req) {
        if (req == null) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.INVALID_JSON,
                    "null request",
                    "req must not be null");
        }
        MongoPipeService.AnalysisResult r = service.analyze(req.pipelineId(), req.pipelineJson(), req.failOnError());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量分析。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/analyze/batch")
    public ResponseEntity<MongoPipeBatchApiResponse> analyzeBatch(@RequestBody MongoPipeBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.INVALID_JSON,
                    "null batch",
                    "items must not be null");
        }
        MongoPipeService.BatchResult br = service.analyzeBatch(batch.items());
        List<MongoPipeApiResponse> results = new ArrayList<>(br.results().size());
        for (MongoPipeService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new MongoPipeBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(MongoPipeException.class)
    public ResponseEntity<MongoPipeErrorResponse> handle(MongoPipeException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_JSON -> HttpStatus.BAD_REQUEST;
            case INVALID_STAGE_SHAPE -> HttpStatus.BAD_REQUEST;
            case MISSING_REQUIRED_FIELD -> HttpStatus.BAD_REQUEST;
            case UNKNOWN_STAGE -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case DEPTH_TRUNCATED -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(MongoPipeErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private MongoPipeApiResponse toResponse(MongoPipeService.AnalysisResult r) {
        return new MongoPipeApiResponse(
                r.pipelineId(),
                r.stageTableVersion(),
                r.summaryVersion(),
                r.stageCount(),
                r.truncatedCount(),
                r.stageSummaries(),
                r.referenceWitnesses(),
                r.orderSuggestions(),
                r.diagnostics(),
                r.success());
    }
}
