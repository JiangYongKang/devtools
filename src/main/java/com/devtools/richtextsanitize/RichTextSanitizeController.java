package com.devtools.richtextsanitize;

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
 * 富文本消毒对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；消毒逻辑单源委托 Service。
 *
 * 与 DOMPurify 联调说明（写在 DOC）：
 * - 生产环境浏览器端联调需使用 DOMPurify，配置与本包白名单对齐；
 * - 本 Controller 不依赖真实浏览器渲染引擎，仅提供静态消毒服务。
 *
 * 剔除与整文拒绝差异：
 * - 剔除：success=true 且 strippedCount > 0，返回 sanitizedHtml；
 * - 整文拒绝：抛出异常映射为 400/413 等 HTTP 状态码。
 */
@RestController
@RequestMapping("/api/richtext-sanitize")
public class RichTextSanitizeController {

    private final RichTextSanitizeService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public RichTextSanitizeController(RichTextSanitizeService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条富文本消毒。
     * 先校验策略版本，再执行消毒；failOn* 为 true 时对应场景会抛异常。
     */
    @PostMapping("/sanitize")
    public ResponseEntity<RichTextSanitizeApiResponse> sanitize(@RequestBody RichTextSanitizeApiRequest req) {
        if (req == null) {
            throw new RichTextSanitizeException(
                    RichTextSanitizeException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        service.validatePolicyVersion(req.policyVersion());
        RichTextSanitizeService.SanitizeResult r = service.sanitize(
                req.docId(), req.html(), req.failOnUnknownTag(), req.failOnNestedDepth());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量消毒。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/sanitize/batch")
    public ResponseEntity<RichTextSanitizeBatchApiResponse> sanitizeBatch(
            @RequestBody RichTextSanitizeBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new RichTextSanitizeException(
                    RichTextSanitizeException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        RichTextSanitizeService.BatchResult br = service.sanitizeBatch(batch.items());
        List<RichTextSanitizeApiResponse> results = new ArrayList<>(br.results().size());
        for (RichTextSanitizeService.SanitizeResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new RichTextSanitizeBatchApiResponse(
                results,
                br.partialFailures(),
                br.partialFailures().isEmpty()));
    }

    @ExceptionHandler(RichTextSanitizeException.class)
    public ResponseEntity<RichTextSanitizeErrorResponse> handle(RichTextSanitizeException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_FORMAT -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case VERSION_MISMATCH -> HttpStatus.BAD_REQUEST;
            case NESTING_BLOCKED -> HttpStatus.BAD_REQUEST;
            case UNKNOWN_TAG_BLOCKED -> HttpStatus.BAD_REQUEST;
            case DOCUMENT_TRUNCATED -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(RichTextSanitizeErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private RichTextSanitizeApiResponse toResponse(RichTextSanitizeService.SanitizeResult r) {
        return new RichTextSanitizeApiResponse(
                r.docId(),
                r.policyVersion(),
                r.whitelistVersion(),
                r.sanitizedHtml(),
                r.summary(),
                r.success(),
                r.strippedCount(),
                r.witnessTruncated(),
                r.witnesses(),
                r.unknownTags());
    }
}
