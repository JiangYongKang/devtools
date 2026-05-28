package com.devtools.topicpage;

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
 * 专题页面编排对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/环检测/草稿登记/witness 聚合单源委托 Service。
 * 禁止在 Controller 层复制第二套组件相等语义或环检测逻辑。
 *
 * 与其他任务差异已在 DOC 重申：
 * - 本 Controller 不接受其他任务字段。
 * - 环阻断、组件未知、布局冲突、草稿截断、批量部分失败为单源逻辑，禁止跨包复写。
 * - 调用方若需其他任务能力，应访问各自包的端点。
 */
@RestController
@RequestMapping("/api/topic-page")
public class TopicPageController {

    private final TopicPageService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public TopicPageController(TopicPageService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条编排分析与草稿登记。
     * failOnCycle=true 时若存在环依赖则整体抛 CYCLE_BLOCKED（400）。
     */
    @PostMapping("/analyze")
    public ResponseEntity<TopicPageApiResponse> analyze(@RequestBody TopicPageApiRequest req) {
        if (req == null) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        TopicPageService.AnalysisResult r = service.analyzeAndSaveDraft(
                req.topicId(),
                req.layoutText(),
                req.failOnCycle(),
                req.idempotencyKey(),
                req.ruleVersion());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量编排预检。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/analyze/batch")
    public ResponseEntity<TopicPageBatchApiResponse> analyzeBatch(
            @RequestBody TopicPageBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        TopicPageService.BatchResult br = service.analyzeBatch(batch.items());
        List<TopicPageApiResponse> results = new ArrayList<>(br.results().size());
        for (TopicPageService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new TopicPageBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(TopicPageException.class)
    public ResponseEntity<TopicPageErrorResponse> handle(TopicPageException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_FORMAT -> HttpStatus.BAD_REQUEST;
            case UNKNOWN_COMPONENT_TYPE -> HttpStatus.BAD_REQUEST;
            case CYCLE_BLOCKED -> HttpStatus.BAD_REQUEST;
            case LAYOUT_CONFLICT -> HttpStatus.BAD_REQUEST;
            case DRAFT_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case RULE_VERSION_MISMATCH -> HttpStatus.BAD_REQUEST;
            case MISSING_REQUIRED -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(TopicPageErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 组件相等语义与环检测逻辑单源在 Service，此处仅字段映射。
     */
    private TopicPageApiResponse toResponse(TopicPageService.AnalysisResult r) {
        return new TopicPageApiResponse(
                r.topicId(),
                r.ruleVersion(),
                r.orchestrationDigest(),
                r.componentCount(),
                r.dependencyEdgeCount(),
                r.valid(),
                r.draftVersion(),
                r.draftSaved(),
                r.cannotSaveReason(),
                r.cycleWitnesses(),
                r.missingRequired(),
                r.layoutConflicts(),
                r.unknownComponents(),
                r.diagnostics(),
                r.success());
    }
}
