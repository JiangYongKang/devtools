package com.devtools.sqlparam;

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
 * SQL 参数化识别对外 HTTP 门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/聚合/批量单源委托 Service。
 * 禁止在本层复制任何字符串扫描或相等语义。
 *
 * 与任务 018 SQL 排版职责差异已在 DOC 重申：
 *   - 端点路径：/api/sqlparam vs /api/sqlbeauty
 *   - 本 Controller 不接受排版相关字段（indentWidth、keywordCase 等）
 *   - 冲突决胜规则为占位符 witness + 严重级别分级，不与 018 跨包复写
 *   - 调用方若需 SQL 排版能力，应访问 018 包的端点
 */
@RestController
@RequestMapping("/api/sqlparam")
public class SqlParamController {

    private final SqlParamService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public SqlParamController(SqlParamService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 SQL 参数化识别。
     * 当存在 ERROR 级别警告时 success=false，但仍返回分析结果供调用方参考。
     */
    @PostMapping("/analyze")
    public ResponseEntity<SqlParamApiResponse> analyze(@RequestBody SqlParamApiRequest req) {
        if (req == null) {
            throw new SqlParamException(
                    SqlParamException.ErrorCode.NULL_INPUT,
                    "null request",
                    "request body must not be null");
        }
        SqlParamService.AnalysisResult r = service.analyze(req.sql(), req.dialect(), req.analyzeSubquery());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量分析。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/analyze/batch")
    public ResponseEntity<SqlParamBatchApiResponse> analyzeBatch(@RequestBody SqlParamApiRequest.Batch batch) {
        if (batch == null || batch.items() == null) {
            throw new SqlParamException(
                    SqlParamException.ErrorCode.NULL_INPUT,
                    "null batch",
                    "items must not be null");
        }
        SqlParamService.BatchResult br = service.analyzeBatch(batch.items());
        List<SqlParamApiResponse> results = new ArrayList<>(br.results().size());
        for (SqlParamService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        boolean success = br.partialFailures().isEmpty();
        return ResponseEntity.ok(new SqlParamBatchApiResponse(
                success,
                SqlParamLimits.DIALECT_VERSION,
                results,
                br.partialFailures()));
    }

    @ExceptionHandler(SqlParamException.class)
    public ResponseEntity<SqlParamErrorResponse> handle(SqlParamException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case NULL_INPUT -> HttpStatus.BAD_REQUEST;
            case EMPTY_INPUT -> HttpStatus.BAD_REQUEST;
            case INPUT_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
            case DEPTH_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case DIALECT_NOT_SUPPORTED -> HttpStatus.BAD_REQUEST;
            case PARSE_FAILED -> HttpStatus.BAD_REQUEST;
            case BATCH_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
            case TRUNCATED_STRING -> HttpStatus.BAD_REQUEST;
            case LOW_CONFIDENCE_WARNING -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(SqlParamErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 -> HTTP 响应体转换；不做语义变更。
     * 字段映射一一对应，确保序列化稳定性。
     */
    private SqlParamApiResponse toResponse(SqlParamService.AnalysisResult r) {
        return new SqlParamApiResponse(
                r.dialectVersion(),
                r.escapeRuleVersion(),
                r.success(),
                r.whereClauseCount(),
                r.totalLiteralCount(),
                r.totalPlaceholderCount(),
                r.whereClauses(),
                r.warnings(),
                r.confidence());
    }
}
