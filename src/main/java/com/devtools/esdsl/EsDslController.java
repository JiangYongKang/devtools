package com.devtools.esdsl;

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
 * Elasticsearch Query DSL 摘要对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/遍历/统计/批量单源委托 Service。
 *
 * 与任务 079 全文检索构造助手、183 NoSQL 排版的差异：
 * - 079 路径 /api/ftquery，使用 root/dialect 字段，职责为查询构造
 * - 183 路径 /api/nosql-layout，职责为文档排版
 * - 本 Controller 路径 /api/es-dsl，使用 dsl/dslId 字段，职责为 DSL 摘要分析
 * - 三者路径与字段命名空间无复用，禁止跨包调用对方端点。
 */
@RestController
@RequestMapping("/api/es-dsl")
public class EsDslController {

    private final EsDslService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public EsDslController(EsDslService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 DSL 摘要。
     * failOnScript=true 时若检测到 script 字段则整体抛 SCRIPT_BLOCKED（400）。
     */
    @PostMapping("/summarize")
    public ResponseEntity<EsDslApiResponse> summarize(@RequestBody EsDslApiRequest req) {
        if (req == null) {
            throw new EsDslException(
                    EsDslException.ErrorCode.INVALID_JSON,
                    "null request",
                    "req must not be null");
        }
        if (req.dsl() == null) {
            throw new EsDslException(
                    EsDslException.ErrorCode.INVALID_JSON,
                    "null DSL",
                    "dsl must not be null");
        }
        String dslId = req.dslId() != null ? req.dslId() : "default";
        EsDslApiResponse r = service.summarize(
                dslId, req.dsl(), req.failOnScriptOrDefault(), req.warnOnWildcardOrDefault());
        return ResponseEntity.ok(r);
    }

    /**
     * 中文说明：批量摘要。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/summarize/batch")
    public ResponseEntity<EsDslBatchApiResponse> summarizeBatch(@RequestBody EsDslBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new EsDslException(
                    EsDslException.ErrorCode.INVALID_JSON,
                    "null batch",
                    "items must not be null");
        }
        EsDslService.BatchResult br = service.summarizeBatch(batch.items());
        List<EsDslApiResponse> results = new ArrayList<>(br.results().size());
        for (EsDslApiResponse r : br.results()) {
            results.add(r);
        }
        return ResponseEntity.ok(new EsDslBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(EsDslException.class)
    public ResponseEntity<EsDslErrorResponse> handle(EsDslException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_JSON -> HttpStatus.BAD_REQUEST;
            case DEPTH_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case SCRIPT_BLOCKED -> HttpStatus.BAD_REQUEST;
            case UNSUPPORTED_CONSTRUCT -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(EsDslErrorResponse.of(ex));
    }
}
