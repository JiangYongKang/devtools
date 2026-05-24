package com.devtools.gqlbind;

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
 * GraphQL 变量绑定检查对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/绑定/检测/批量单源委托 Service。
 *
 * 与任务 030 查询排版、109 OpenAPI 边界的差异已在 DOC 重申：
 * - 030 端点返回格式化后的 GraphQL 文本；本端点返回变量绑定分析结果。
 * - 109 端点处理 OpenAPI $ref 语义；本端点不处理 $ref 或缩进。
 * - 调用方若需排版或 OpenAPI 能力，应访问各自包的端点。
 */
@RestController
@RequestMapping("/api/gql-bind")
public class GqlBindController {

    private final GqlBindService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public GqlBindController(GqlBindService service) {
        this.service = service;
    }

    /**
     * 中文说明：单文档变量绑定检查。
     * failOnUndefined=true 时若存在未定义变量则整体抛 UNDEFINED_VARIABLE（400）。
     */
    @PostMapping("/analyze")
    public ResponseEntity<GqlBindApiResponse> analyze(@RequestBody GqlBindApiRequest req) {
        if (req == null) {
            throw new GqlBindException(
                    GqlBindException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        GqlBindService.AnalysisResult r = service.analyze(req.documentId(), req.document(), req.failOnUndefined());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量检查。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/analyze/batch")
    public ResponseEntity<GqlBindBatchApiResponse> analyzeBatch(@RequestBody GqlBindBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new GqlBindException(
                    GqlBindException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        GqlBindService.BatchResult br = service.analyzeBatch(batch.items());
        List<GqlBindApiResponse> results = new ArrayList<>(br.results().size());
        for (GqlBindService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        boolean success = br.partialFailures().isEmpty()
                && br.results().stream().allMatch(r -> r != null && r.success());
        return ResponseEntity.ok(new GqlBindBatchApiResponse(results, br.partialFailures(), success));
    }

    @ExceptionHandler(GqlBindException.class)
    public ResponseEntity<GqlBindErrorResponse> handle(GqlBindException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_FORMAT -> HttpStatus.BAD_REQUEST;
            case PARSE_ERROR -> HttpStatus.BAD_REQUEST;
            case UNDEFINED_VARIABLE -> HttpStatus.BAD_REQUEST;
            case DUPLICATE_OPERATION -> HttpStatus.BAD_REQUEST;
            case UNSUPPORTED_CONSTRUCT -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(GqlBindErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private GqlBindApiResponse toResponse(GqlBindService.AnalysisResult r) {
        return new GqlBindApiResponse(
                r.documentId(),
                r.dialectVersion(),
                r.inlineFragmentRuleVersion(),
                r.operationCount(),
                r.fragmentCount(),
                r.operationBindings(),
                r.unusedVariables(),
                r.undefinedVariables(),
                r.duplicateOperations(),
                r.parseErrors(),
                r.diagnostics(),
                r.success());
    }
}
