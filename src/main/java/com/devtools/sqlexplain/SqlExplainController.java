package com.devtools.sqlexplain;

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
 * SQL 执行计划分析对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；
 * 解析/指标抽取/慢节点排序/高亮摘要单源委托 Service。
 *
 * 与任务 018 SQL 排版、181 WHERE 参数化的差异已在 DOC 重申：
 * - 本 Controller 不接受 SQL 源码格式化或谓词参数化字段。
 * - 仅解析 EXPLAIN 输出文本，不连接真实数据库。
 * - 调用方若需 SQL 排版或参数化能力，应访问各自包的端点。
 *
 * 禁止在 Controller 层复制第二套节点 ID 相等语义或排序逻辑。
 */
@RestController
@RequestMapping("/api/sqlexplain")
public class SqlExplainController {

    private final SqlExplainService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public SqlExplainController(SqlExplainService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条执行计划分析。
     * dialect 可选：AUTO（自动检测）/ POSTGRES / MYSQL
     * formatHint 标记格式：TEXT / JSON（当前仅支持 TEXT，JSON 会返回 FORMAT_UNKNOWN）
     */
    @PostMapping("/analyze")
    public ResponseEntity<SqlExplainApiResponse> analyze(@RequestBody SqlExplainApiRequest req) {
        if (req == null) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.NULL_INPUT,
                    "null request",
                    "req must not be null");
        }
        if (req.planText() == null) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.NULL_INPUT,
                    "null plan text",
                    "planText must not be null");
        }
        SqlExplainService.AnalysisResult r = service.analyze(
                req.planId(),
                req.planText(),
                req.dialectOrDefault(),
                req.topNOrDefault(),
                req.deviationThresholdOrDefault(),
                req.includeNodeDetailsOrDefault());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量分析。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/analyze/batch")
    public ResponseEntity<SqlExplainBatchApiResponse> analyzeBatch(
            @RequestBody SqlExplainBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        SqlExplainService.BatchResult br = service.analyzeBatch(batch.items());
        List<SqlExplainApiResponse> results = new ArrayList<>(br.results().size());
        for (SqlExplainService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new SqlExplainBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(SqlExplainException.class)
    public ResponseEntity<SqlExplainErrorResponse> handle(SqlExplainException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case NULL_INPUT, EMPTY_INPUT, INVALID_FORMAT, UNKNOWN_DIALECT,
                    PARSE_FAILED -> HttpStatus.BAD_REQUEST;
            case FORMAT_UNKNOWN -> HttpStatus.BAD_REQUEST;
            case NODES_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case PLAN_TRUNCATED -> HttpStatus.BAD_REQUEST;
            case BATCH_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(SqlExplainErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 单源转换，禁止在适配层复制第二套逻辑。
     */
    private SqlExplainApiResponse toResponse(SqlExplainService.AnalysisResult r) {
        return new SqlExplainApiResponse(
                r.planId(),
                r.dialectTableVersion(),
                r.detectedDialect(),
                r.detectedFormat(),
                r.totalNodes(),
                r.maxDepth(),
                r.isTruncated(),
                r.isAnalyzed(),
                r.nodeTypeDistribution(),
                r.seqScanWarnings(),
                r.maxCostWitness(),
                r.maxTimeWitness(),
                r.topSlowNodes(),
                r.deviationWarnings(),
                r.highlights(),
                r.nodeDetails(),
                r.success());
    }
}
