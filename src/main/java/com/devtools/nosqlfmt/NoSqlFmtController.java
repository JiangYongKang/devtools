package com.devtools.nosqlfmt;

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
 * NoSQL 查询 DSL 格式化对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/排版/诊断/批量单源委托 Service。
 *
 * 与任务 019 YAML/JSON 互转、185 Mongo 聚合管道的差异：
 * - 019 端点 /api/yaml-json/convert，做双向格式转换；
 * - 185 端点 /api/mongo-pipe/summarize，做 pipeline 摘要；
 * - 本任务端点 /api/nosql-fmt/format，做查询 DSL 排版与诊断；
 * - 三包禁止跨包复写 Controller 逻辑。
 */
@RestController
@RequestMapping("/api/nosql-fmt")
public class NoSqlFmtController {

    private final NoSqlFmtService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public NoSqlFmtController(NoSqlFmtService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条查询格式化。
     * 返回格式化后的文本与诊断列表；warning 不阻断，error 导致 success=false。
     */
    @PostMapping("/format")
    public ResponseEntity<NoSqlFmtApiResponse> format(@RequestBody NoSqlFmtApiRequest req) {
        if (req == null) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        if (req.queryText() == null) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.INVALID_FORMAT,
                    "null queryText",
                    "queryText must not be null");
        }

        NoSqlFmtService.FormatOptions options = new NoSqlFmtService.FormatOptions(
                req.indentSpaces(),
                req.sortKeys(),
                req.preserveArrayOrder(),
                req.warnOnTrailingComma());

        NoSqlFmtService.FormatResult r = service.format(req.queryId(), req.queryText(), options);
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量格式化。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/format/batch")
    public ResponseEntity<NoSqlFmtBatchApiResponse> formatBatch(@RequestBody NoSqlFmtBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }

        List<NoSqlFmtService.BatchItem> items = new ArrayList<>(batch.items().size());
        for (NoSqlFmtApiRequest r : batch.items()) {
            if (r == null) {
                items.add(null);
            } else {
                items.add(new NoSqlFmtService.BatchItem(
                        r.queryId(),
                        r.queryText(),
                        r.indentSpaces(),
                        r.sortKeys(),
                        r.preserveArrayOrder(),
                        r.warnOnTrailingComma()));
            }
        }

        NoSqlFmtService.BatchResult br = service.formatBatch(items);

        List<NoSqlFmtApiResponse> results = new ArrayList<>(br.results().size());
        for (NoSqlFmtService.FormatResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }

        boolean success = br.partialFailures().isEmpty();
        return ResponseEntity.ok(new NoSqlFmtBatchApiResponse(results, br.partialFailures(), success));
    }

    @ExceptionHandler(NoSqlFmtException.class)
    public ResponseEntity<NoSqlFmtErrorResponse> handle(NoSqlFmtException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case SYNTAX_ERROR, INVALID_FORMAT, TRAILING_COMMA -> HttpStatus.BAD_REQUEST;
            case DEPTH_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(NoSqlFmtErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private NoSqlFmtApiResponse toResponse(NoSqlFmtService.FormatResult r) {
        return new NoSqlFmtApiResponse(
                r.queryId(),
                NoSqlFmtLimits.DSL_VERSION,
                NoSqlFmtLimits.OPERATOR_TABLE_VERSION,
                r.maxNestingDepth(),
                r.totalKeyCount(),
                r.formattedText(),
                r.diagnostics(),
                r.success());
    }
}
