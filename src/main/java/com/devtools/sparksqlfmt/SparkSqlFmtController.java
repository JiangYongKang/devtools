package com.devtools.sparksqlfmt;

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
 * Spark SQL 格式化对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；词法/格式化/CTE 识别单源委托 Service。
 *
 * 与任务 018 SQL 排版、190 Flink SQL 的差异已在 DOC 重申：
 * - 本 Controller 端点路径为 /api/spark-sql-fmt，与 018 的 /api/sqlbeauty、190 的路径隔离。
 * - 本 Controller 不接受 dialect 字段，固定为 Spark SQL 方言。
 * - 本 Controller 返回 cteChain 与 unsupportedClauses 字段，018/190 不提供。
 * - 调用方若需通用 SQL 或 Flink SQL 能力，应访问各自包的端点。
 */
@RestController
@RequestMapping("/api/spark-sql-fmt")
public class SparkSqlFmtController {

    private final SparkSqlFmtService service;

    /**
     * 中文说明：构造注入，不做静态单例，便于单元测试替换。
     */
    public SparkSqlFmtController(SparkSqlFmtService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 SQL 格式化。
     * 与批量接口共用 Service 层逻辑，输出格式化文本、CTE 链摘要、不支持子句警告。
     */
    @PostMapping("/format")
    public ResponseEntity<SparkSqlFmtApiResponse> format(@RequestBody SparkSqlFmtApiRequest req) {
        if (req == null) {
            throw new SparkSqlFmtException(
                    SparkSqlFmtException.ErrorCode.NULL_INPUT,
                    "null request",
                    "req must not be null");
        }
        SparkSqlFmtService.FormatOptions opts = new SparkSqlFmtService.FormatOptions(
                req.keywordCase(),
                req.indentWidth(),
                req.commentPolicy(),
                req.uppercasedInBackticks());
        SparkSqlFmtService.FormatResult r = service.format(req.sql(), opts);
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量格式化。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/format/batch")
    public ResponseEntity<SparkSqlFmtBatchApiResponse> formatBatch(@RequestBody SparkSqlFmtBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new SparkSqlFmtException(
                    SparkSqlFmtException.ErrorCode.NULL_INPUT,
                    "null batch",
                    "items must not be null");
        }
        List<SparkSqlFmtService.BatchItem> items = new ArrayList<>(batch.items().size());
        for (SparkSqlFmtApiRequest req : batch.items()) {
            if (req == null) {
                items.add(null);
            } else {
                items.add(new SparkSqlFmtService.BatchItem(
                        req.sql(),
                        new SparkSqlFmtService.FormatOptions(
                                req.keywordCase(),
                                req.indentWidth(),
                                req.commentPolicy(),
                                req.uppercasedInBackticks())));
            }
        }
        SparkSqlFmtService.BatchResult br = service.formatBatch(items);
        List<SparkSqlFmtApiResponse> results = new ArrayList<>(br.results().size());
        for (SparkSqlFmtService.FormatResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        List<SparkSqlFmtBatchApiResponse.BatchFailure> failures = new ArrayList<>(br.partialFailures().size());
        for (SparkSqlFmtService.BatchFailure f : br.partialFailures()) {
            failures.add(new SparkSqlFmtBatchApiResponse.BatchFailure(
                    f.index(),
                    f.errorCode(),
                    f.message()));
        }
        return ResponseEntity.ok(new SparkSqlFmtBatchApiResponse(results, failures));
    }

    @ExceptionHandler(SparkSqlFmtException.class)
    public ResponseEntity<SparkSqlFmtErrorResponse> handle(SparkSqlFmtException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case NULL_INPUT, EMPTY_INPUT, INVALID_KEYWORD_CASE, INVALID_INDENT_WIDTH,
                 UNTERMINATED_STRING, UNTERMINATED_COMMENT, UNTERMINATED_BACKTICK,
                 UNMATCHED_PAREN, PARSE_FAILED -> HttpStatus.BAD_REQUEST;
            case FRAGMENT_TOO_LARGE, BATCH_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
            case NESTING_TOO_DEEP -> HttpStatus.BAD_REQUEST;
            case UNSUPPORTED_SPARK_CLAUSE -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(SparkSqlFmtErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private SparkSqlFmtApiResponse toResponse(SparkSqlFmtService.FormatResult r) {
        return new SparkSqlFmtApiResponse(
                r.formattedSql(),
                r.dialectVersion(),
                r.nestingDepth(),
                r.fragmentSizeBytes(),
                r.cteChain(),
                r.unsupportedClauses(),
                r.diagnostics(),
                r.success());
    }
}
