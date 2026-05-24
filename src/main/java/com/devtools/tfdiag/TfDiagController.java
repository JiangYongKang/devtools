package com.devtools.tfdiag;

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
 * Terraform/HCL 依赖图分析对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/图构建/环检测单源委托 Service。
 *
 * 静态图分析边界声明：
 * - 不执行 terraform plan；
 * - 不访问真实 state 或 provider；
 * - 仅对输入文本做静态引用分析；
 * - 图为静态引用分析而非 state 真值。
 *
 * 并发语义：只读输入，不修改任何状态。
 */
@RestController
@RequestMapping("/api/tf-diag")
public class TfDiagController {

    private final TfDiagService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public TfDiagController(TfDiagService service) {
        this.service = service;
    }

    /**
     * 中文说明：单文件依赖图分析。
     * failOnCycle=true 时若检测到环则整体抛 CYCLE_DETECTED（400）。
     * failOnUnresolved=true 时若存在未解析引用抛 UNRESOLVED_REFERENCE（400）。
     */
    @PostMapping("/analyze")
    public ResponseEntity<TfDiagApiResponse> analyze(@RequestBody(required = false) TfDiagApiRequest req) {
        if (req == null) {
            throw new TfDiagException(
                    TfDiagException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        if (req.hclContent() == null) {
            throw new TfDiagException(
                    TfDiagException.ErrorCode.INVALID_FORMAT,
                    "null HCL content",
                    "hclContent must not be null");
        }
        TfDiagService.AnalysisResult r = service.analyze(
                req.requestId(),
                req.hclContent(),
                req.failOnCycle(),
                req.failOnUnresolved(),
                req.exportDot(),
                req.includeModulePrefixes());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量分析。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/analyze/batch")
    public ResponseEntity<TfDiagBatchApiResponse> analyzeBatch(@RequestBody(required = false) TfDiagBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new TfDiagException(
                    TfDiagException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        TfDiagService.BatchResult br = service.analyzeBatch(batch.items());
        List<TfDiagApiResponse> results = new ArrayList<>(br.results().size());
        for (TfDiagService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new TfDiagBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(TfDiagException.class)
    public ResponseEntity<TfDiagErrorResponse> handle(TfDiagException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_FORMAT, PARSE_FAILURE -> HttpStatus.BAD_REQUEST;
            case CYCLE_DETECTED, UNRESOLVED_REFERENCE -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(TfDiagErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 禁止在此处复制第二套资源地址相等语义。
     */
    private TfDiagApiResponse toResponse(TfDiagService.AnalysisResult r) {
        return new TfDiagApiResponse(
                r.requestId(),
                r.parserVersion(),
                r.resourceCount(),
                r.moduleCount(),
                r.edgeCount(),
                r.hasCycle(),
                r.hasUnresolved(),
                r.truncated(),
                r.dotGraph(),
                r.edges(),
                r.cycleWitnesses(),
                r.unresolvedReferences(),
                r.parseFailures(),
                r.success());
    }

    /**
     * 中文说明：批量请求 DTO。
     * 与批量端点一一对应；items 为待分析的请求列表。
     */
    public record TfDiagBatchApiRequest(
            List<TfDiagApiRequest> items) {
    }
}
