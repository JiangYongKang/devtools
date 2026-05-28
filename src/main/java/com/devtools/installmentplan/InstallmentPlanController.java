package com.devtools.installmentplan;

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
 * 分期计划对外 HTTP 门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；生成/校验/witness/版本登记单源委托 Service。
 * 禁止在适配层复制第二套期次合计语义。
 *
 * 与其他任务包（payvoucher/abacpolicy）的端点路径不重合。
 * 提前结清占位须在注释与 DOC 一致：PREPAYMENT_PLACEHOLDER。
 */
@RestController
@RequestMapping("/api/installment-plan")
public class InstallmentPlanController {

    private final InstallmentPlanService service;

    /**
     * 中文说明：构造注入，不做静态单例，便于单元测试替换。
     */
    public InstallmentPlanController(InstallmentPlanService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条计划生成。
     * 生成成功返回 200；参数非法或规则违规抛对应异常由 handle 映射为 HTTP 错误体。
     * 禁止将「计划已生成」与「参数不足无法生成」混为同一结果码而不带原因字段。
     */
    @PostMapping("/generate")
    public ResponseEntity<InstallmentPlanApiResponse> generate(@RequestBody InstallmentPlanApiRequest req) {
        if (req == null) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.INVALID_REQUEST,
                    "null request",
                    "req must not be null");
        }
        InstallmentPlanService.GenerationResult r = service.generate(
                req.orderId(), req.totalPrincipal(), req.periodCount(),
                req.annualRate(), req.repaymentMethod(),
                req.ruleVersion(), req.idempotencyKey());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量生成。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/generate/batch")
    public ResponseEntity<InstallmentPlanBatchApiResponse> generateBatch(
            @RequestBody InstallmentPlanBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new InstallmentPlanException(
                    InstallmentPlanException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        InstallmentPlanService.BatchGenerationResult br = service.generateBatch(batch.items());
        List<InstallmentPlanApiResponse> results = new ArrayList<>(br.results().size());
        for (InstallmentPlanService.GenerationResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new InstallmentPlanBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(InstallmentPlanException.class)
    public ResponseEntity<InstallmentPlanErrorResponse> handle(InstallmentPlanException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case FIELD_ILLEGAL -> HttpStatus.BAD_REQUEST;
            case PERIOD_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case INTEREST_RATE_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case RULE_VERSION_MISMATCH -> HttpStatus.BAD_REQUEST;
            case AMOUNT_NOT_CLOSED -> HttpStatus.BAD_REQUEST;
            case PLAN_SIZE_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case BATCH_SIZE_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case GENERATION_FAILED -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(InstallmentPlanErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 计划生成、期次校验、差额 witness、账期表登记与对外适配逻辑单源，
     * 禁止在适配层复制第二套期次合计语义。
     */
    private InstallmentPlanApiResponse toResponse(InstallmentPlanService.GenerationResult r) {
        return new InstallmentPlanApiResponse(
                r.orderId(),
                r.source(),
                r.planRuleVersion(),
                r.accountPeriodVersion(),
                r.periods(),
                r.sumCheck(),
                r.discrepancyWitnesses(),
                r.idempotencyKey(),
                r.accountPeriodId(),
                r.versionSeq(),
                r.registeredAt(),
                r.success());
    }
}
