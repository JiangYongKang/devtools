package com.devtools.cypherfmt;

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
 * Cypher 查询格式化对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/排版/诊断/批量单源委托 Service。
 *
 * 与任务 018 SQL 排版、087 图拓扑排序的差异已在 DOC 重申：
 * - 018 端点 /api/sql-beauty/format，字段 sqlText/keywordCase/indentWidth。
 * - 087 端点 /api/graph-sort/toposort，字段 edges/vertices/sortMode。
 * - 本 Controller 端点 /api/cypher-fmt/format，字段 cypherText/preserveComments/indentWidth。
 * - 调用方若需 SQL 或图排序能力，应访问各自包的端点。
 */
@RestController
@RequestMapping("/api/cypher-fmt")
public class CypherFmtController {

    private final CypherFmtService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public CypherFmtController(CypherFmtService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 Cypher 查询格式化。
     * 解析失败（未闭合括号/引号）时 success=false 但仍返回 200，diagnostics 含错误位置；
     * 深度超限或体量超限抛异常返回 4xx。
     */
    @PostMapping("/format")
    public ResponseEntity<CypherFmtApiResponse> format(@RequestBody CypherFmtApiRequest req) {
        if (req == null) {
            throw new CypherFmtException(
                    CypherFmtException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        if (req.cypherText() == null) {
            throw new CypherFmtException(
                    CypherFmtException.ErrorCode.INVALID_FORMAT,
                    "null cypherText",
                    "cypherText must not be null");
        }
        CypherFmtService.FormatResult r = service.format(
                req.queryId(),
                req.cypherText(),
                req.preserveComments(),
                req.indentWidth());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量格式化。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, errorCode, message, position)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/format/batch")
    public ResponseEntity<CypherFmtBatchApiResponse> formatBatch(@RequestBody CypherFmtBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new CypherFmtException(
                    CypherFmtException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        CypherFmtService.BatchResult br = service.formatBatch(batch.items());
        List<CypherFmtApiResponse> results = new ArrayList<>(br.results().size());
        for (CypherFmtService.FormatResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new CypherFmtBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(CypherFmtException.class)
    public ResponseEntity<CypherFmtErrorResponse> handle(CypherFmtException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case PARSE_FAILURE -> HttpStatus.BAD_REQUEST;
            case DEPTH_REJECTED -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case INVALID_FORMAT -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(CypherFmtErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private CypherFmtApiResponse toResponse(CypherFmtService.FormatResult r) {
        return new CypherFmtApiResponse(
                r.queryId(),
                r.dialectVersion(),
                r.formattedText(),
                r.clauseBoundaries(),
                r.paramSummaries(),
                r.diagnostics(),
                r.maxNestingDepth(),
                r.success());
    }
}
