package com.devtools.flinksql;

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
 * Flink SQL 窗口语义注释对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/注释/诊断/批量单源委托 Service。
 *
 * 与任务 018 SQL 排版、189 Spark SQL 的差异已在 DOC 重申：
 * - 本 Controller 不接受 indentWidth 或 preserveComments 字段。
 * - 窗口注释规则为 GROUP WINDOW 骨架 + 时间属性占位，不与 018/189 跨包复写。
 * - 调用方若需排版/CTE 缩进能力，应访问各自包的端点。
 */
@RestController
@RequestMapping("/api/flink-sql")
public class FlinkSqlController {

    private final FlinkSqlService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public FlinkSqlController(FlinkSqlService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 SQL 窗口语义注释。
     * 返回窗口注释骨架、时间属性占位、水线摘要与诊断列表。
     * warning 与 error 通过 severity 字段区分，禁止混为同一级别。
     */
    @PostMapping("/window-annotate")
    public ResponseEntity<FlinkSqlApiResponse> annotate(@RequestBody FlinkSqlApiRequest req) {
        if (req == null) {
            throw new FlinkSqlException(
                    FlinkSqlException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        FlinkSqlService.AnalysisResult r = service.analyze(req.sqlId(), req.sqlText());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量注释。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/window-annotate/batch")
    public ResponseEntity<FlinkSqlBatchApiResponse> annotateBatch(@RequestBody FlinkSqlBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new FlinkSqlException(
                    FlinkSqlException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        FlinkSqlService.BatchResult br = service.analyzeBatch(batch.items());
        List<FlinkSqlApiResponse> results = new ArrayList<>(br.results().size());
        for (FlinkSqlService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        List<FlinkSqlBatchApiResponse.BatchFailure> failures = new ArrayList<>(br.partialFailures().size());
        for (FlinkSqlService.BatchFailure f : br.partialFailures()) {
            failures.add(new FlinkSqlBatchApiResponse.BatchFailure(f.index(), f.errorCode(), f.message()));
        }
        return ResponseEntity.ok(new FlinkSqlBatchApiResponse(results, failures));
    }

    @ExceptionHandler(FlinkSqlException.class)
    public ResponseEntity<FlinkSqlErrorResponse> handle(FlinkSqlException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_FORMAT -> HttpStatus.BAD_REQUEST;
            case PARSE_FAILED -> HttpStatus.BAD_REQUEST;
            case DIALECT_NOT_SUPPORTED -> HttpStatus.BAD_REQUEST;
            case WINDOW_SEMANTICS_MISSING -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(FlinkSqlErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private FlinkSqlApiResponse toResponse(FlinkSqlService.AnalysisResult r) {
        return new FlinkSqlApiResponse(
                r.sqlId(),
                r.flinkVersion(),
                r.windowRulesVersion(),
                r.timeAttributeRulesVersion(),
                r.windowCount(),
                r.windowAnnotations(),
                r.timeAttributePlaceholders(),
                r.watermarkPlaceholders(),
                r.diagnostics(),
                r.truncated(),
                r.success());
    }
}
