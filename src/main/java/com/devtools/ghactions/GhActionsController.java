package com.devtools.ghactions;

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
 * GitHub Actions Workflow 摘要对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/图分析/批量单源委托 Service。
 *
 * 静态图 disclaimer：本工具执行静态 needs 分析而非运行队列真值，
 * 不连接 GitHub API，环检测基于 YAML 文本解析结果。
 *
 * 路径：/api/gh-actions
 * 与其他任务路径无复用：
 * - 079 路径 /api/ftquery，职责为查询构造
 * - 089 路径 /api/es-dsl，职责为 DSL 摘要分析
 * - 本任务路径 /api/gh-actions，职责为 workflow needs 图分析
 */
@RestController
@RequestMapping("/api/gh-actions")
public class GhActionsController {

    private final GhActionsService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public GhActionsController(GhActionsService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 workflow 摘要。
     * failOnCycle=true 时若检测到 needs 环则整体抛 NEEDS_CYCLE（400）。
     */
    @PostMapping("/summarize")
    public ResponseEntity<GhActionsApiResponse> summarize(@RequestBody GhActionsApiRequest req) {
        if (req == null) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.INVALID_YAML,
                    "null request",
                    "req must not be null");
        }
        if (req.workflowYaml() == null) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.INVALID_YAML,
                    "null workflow",
                    "workflow must not be null");
        }
        String workflowId = req.workflowId() != null ? req.workflowId() : "default";
        GhActionsApiResponse r = service.summarize(
                workflowId,
                req.workflowYaml(),
                req.maskSecretsOrDefault(),
                req.failOnCycleOrDefault());
        return ResponseEntity.ok(r);
    }

    /**
     * 中文说明：批量摘要。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/summarize/batch")
    public ResponseEntity<GhActionsBatchApiResponse> summarizeBatch(@RequestBody GhActionsBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.INVALID_YAML,
                    "null batch",
                    "items must not be null");
        }
        GhActionsService.BatchResult br = service.summarizeBatch(batch.items());
        List<GhActionsApiResponse> results = new ArrayList<>(br.results().size());
        for (GhActionsApiResponse r : br.results()) {
            results.add(r);
        }
        boolean success = br.partialFailures().isEmpty();
        return ResponseEntity.ok(new GhActionsBatchApiResponse(results, br.partialFailures(), success));
    }

    @ExceptionHandler(GhActionsException.class)
    public ResponseEntity<GhActionsErrorResponse> handle(GhActionsException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_YAML -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case NEEDS_CYCLE -> HttpStatus.BAD_REQUEST;
            case UNKNOWN_JOB_REF -> HttpStatus.BAD_REQUEST;
            case JOBS_EXCEEDED -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(GhActionsErrorResponse.of(ex));
    }
}
