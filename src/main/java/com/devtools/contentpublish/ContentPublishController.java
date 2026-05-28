package com.devtools.contentpublish;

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
 * 内容发布治理对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；diff/闸门/witness/登记单源委托 Service。
 *
 * 版本数据由调用方注入占位，不连接真实 CMS 或 CDN；生产上线联调写在 DOC。
 * 相同稿件、基线版本与目标版本下 diff 摘要、闸门结论与 witness 排序确定。
 */
@RestController
@RequestMapping("/api/content-publish")
public class ContentPublishController {

    private final ContentPublishService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public ContentPublishController(ContentPublishService service) {
        this.service = service;
    }

    /**
     * 中文说明：单稿件发布预检。
     * throwOnBlocked=true 时含未闭合阻断项抛 BLOCK_NOT_CLOSED（400）。
     * 回滚与正向发布差异：通过 publishType 字段区分，回滚时含敏感内容变更强制人工确认。
     */
    @PostMapping("/preflight")
    public ResponseEntity<ContentPublishApiResponse> preflight(@RequestBody ContentPublishApiRequest req) {
        if (req == null) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "null request",
                    "req must not be null");
        }
        ContentPublishService.PublishResult r = service.preflight(req, true);
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量预检。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 便于编辑与 on-call 对齐。
     */
    @PostMapping("/preflight/batch")
    public ResponseEntity<ContentPublishBatchApiResponse> preflightBatch(
            @RequestBody ContentPublishApiRequest.BatchRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new ContentPublishException(
                    ContentPublishException.ErrorCode.INVALID_REQUEST,
                    "null batch",
                    "items must not be null");
        }
        ContentPublishService.BatchPublishResult br = service.preflightBatch(batch.items());
        List<ContentPublishApiResponse> results = new ArrayList<>(br.results().size());
        for (ContentPublishService.PublishResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new ContentPublishBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(ContentPublishException.class)
    public ResponseEntity<ContentPublishErrorResponse> handle(ContentPublishException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case VERSION_CONFLICT -> HttpStatus.BAD_REQUEST;
            case BLOCK_NOT_CLOSED -> HttpStatus.BAD_REQUEST;
            case VERSION_SPAN_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case DIFF_TRUNCATED -> HttpStatus.PARTIAL_CONTENT;
            case PARSE_FAILED -> HttpStatus.BAD_REQUEST;
            case BATCH_SIZE_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case IDEMPOTENT_CONFLICT -> HttpStatus.CONFLICT;
            case VERSION_UNPARSABLE -> HttpStatus.BAD_REQUEST;
            case HISTORY_VERSIONS_EXCEEDED -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(ContentPublishErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 单源转换逻辑，禁止在适配层复制第二套版本相等语义。
     */
    private ContentPublishApiResponse toResponse(ContentPublishService.PublishResult r) {
        return new ContentPublishApiResponse(
                r.articleId(),
                r.baselineVersion(),
                r.targetVersion(),
                r.diffSummary(),
                r.blockWitnesses(),
                r.gateConclusion(),
                r.snapshotInfo(),
                r.unparseableLocation(),
                r.idempotencyKey(),
                r.diffRuleVersion(),
                r.gateRuleVersion(),
                r.snapshotVersion(),
                r.retentionPolicy(),
                r.diffTruncated(),
                r.registeredAt(),
                r.success()
        );
    }
}
