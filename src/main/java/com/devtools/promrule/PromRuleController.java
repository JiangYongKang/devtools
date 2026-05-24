package com.devtools.promrule;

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
 * Prometheus 告警规则解析对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/摘要/高 cardinality 检测/批量单源委托 Service。
 *
 * 端点：
 * - POST /api/prom-rule/analyze：单条规则解析
 * - POST /api/prom-rule/analyze/batch：批量规则解析
 *
 * 静态解析 disclaimer：本服务仅做表达式文本静态分析，不连接 Prometheus 做实时 series 采样。
 */
@RestController
@RequestMapping("/api/prom-rule")
public class PromRuleController {

    private final PromRuleService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public PromRuleController(PromRuleService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条规则分析。
     * failOnError=true 时若存在 ERROR 级别诊断则整体抛出异常（400）。
     */
    @PostMapping("/analyze")
    public ResponseEntity<PromRuleApiResponse> analyze(@RequestBody PromRuleApiRequest req) {
        if (req == null) {
            throw new PromRuleException(
                    PromRuleException.ErrorCode.NULL_INPUT,
                    "null request",
                    "req must not be null");
        }
        PromRuleApiRequest.RuleType ruleType = req.ruleType() != null ?
                req.ruleType() : PromRuleApiRequest.RuleType.ALERTING;
        PromRuleService.AnalysisResult r = service.analyze(
                req.ruleId(), req.exprText(), ruleType, req.failOnError());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量分析。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/analyze/batch")
    public ResponseEntity<PromRuleBatchApiResponse> analyzeBatch(@RequestBody PromRuleBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new PromRuleException(
                    PromRuleException.ErrorCode.NULL_INPUT,
                    "null batch",
                    "items must not be null");
        }
        PromRuleService.BatchResult br = service.analyzeBatch(batch.items());
        List<PromRuleApiResponse> results = new ArrayList<>(br.results().size());
        for (PromRuleService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        List<PromRuleBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (PromRuleService.BatchFailure f : br.partialFailures()) {
            failures.add(new PromRuleBatchApiResponse.BatchFailure(
                    f.index(), f.errorCode(), f.message()));
        }
        boolean success = failures.isEmpty();
        return ResponseEntity.ok(new PromRuleBatchApiResponse(results, failures, success));
    }

    @ExceptionHandler(PromRuleException.class)
    public ResponseEntity<PromRuleErrorResponse> handle(PromRuleException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_EXPR, NULL_INPUT -> HttpStatus.BAD_REQUEST;
            case EXPR_TOO_LONG -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case PARSE_TRUNCATED -> HttpStatus.BAD_REQUEST;
            case UNSUPPORTED_SYNTAX -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(PromRuleErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 禁止在此处复制 label matcher 相等语义或高 cardinality 检测逻辑。
     */
    private PromRuleApiResponse toResponse(PromRuleService.AnalysisResult r) {
        return new PromRuleApiResponse(
                r.ruleId(),
                r.functionTableVersion(),
                r.summaryVersion(),
                r.exprTruncated(),
                r.exprSummary(),
                r.labelMatchers(),
                r.functionWitnesses(),
                r.diagnostics(),
                r.success());
    }
}
