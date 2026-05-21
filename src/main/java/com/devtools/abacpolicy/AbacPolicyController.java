package com.devtools.abacpolicy;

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
 * ABAC 策略分析对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/评分/冲突检测/批量单源委托 Service。
 *
 * 与任务 135 RBAC 矩阵、137 OAuth2 scope 的差异已在 DOC 重申：
 * - 本 Controller 不接受 role/permission 或 scope 字段。
 * - 冲突决胜规则为语义冲突 witness + severity 分级，不与 135/137 跨包复写。
 * - 调用方若需 RBAC/OAuth2 能力，应访问各自包的端点。
 */
@RestController
@RequestMapping("/api/abac-policy")
public class AbacPolicyController {

    private final AbacPolicyService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public AbacPolicyController(AbacPolicyService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条策略分析。
     * failOnConflict=true 时若存在 error 级别冲突则整体抛 CONFLICT_BLOCKED（400）。
     */
    @PostMapping("/analyze")
    public ResponseEntity<AbacPolicyApiResponse> analyze(@RequestBody AbacPolicyApiRequest req) {
        if (req == null) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        AbacPolicyService.AnalysisResult r = service.analyze(req.policyId(), req.policyText(), req.failOnConflict());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量分析。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/analyze/batch")
    public ResponseEntity<AbacPolicyBatchApiResponse> analyzeBatch(@RequestBody AbacPolicyBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new AbacPolicyException(
                    AbacPolicyException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        AbacPolicyService.BatchResult br = service.analyzeBatch(batch.items());
        List<AbacPolicyApiResponse> results = new ArrayList<>(br.results().size());
        for (AbacPolicyService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new AbacPolicyBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(AbacPolicyException.class)
    public ResponseEntity<AbacPolicyErrorResponse> handle(AbacPolicyException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_FORMAT -> HttpStatus.BAD_REQUEST;
            case UNKNOWN_ATTRIBUTE -> HttpStatus.BAD_REQUEST;
            case TYPE_MISMATCH -> HttpStatus.BAD_REQUEST;
            case CONFLICT_BLOCKED -> HttpStatus.BAD_REQUEST;
            case UNSUPPORTED_CONSTRUCT -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(AbacPolicyErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private AbacPolicyApiResponse toResponse(AbacPolicyService.AnalysisResult r) {
        return new AbacPolicyApiResponse(
                r.policyId(),
                r.dialectVersion(),
                r.conflictTableVersion(),
                r.ruleCount(),
                r.nodeCount(),
                r.maxDepth(),
                r.readabilityScore(),
                r.readabilityGrade(),
                r.conflicts(),
                r.coverageHints(),
                r.unreachableRules(),
                r.defaultAction(),
                r.diagnostics(),
                r.success());
    }
}
