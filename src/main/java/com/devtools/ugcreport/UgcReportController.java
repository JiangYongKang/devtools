package com.devtools.ugcreport;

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
 * UGC 举报工单对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；
 * 分类/SLA/状态机/witness/版本绑定单源委托 Service。
 *
 * 与其他任务包的端点路径不重合。
 * 禁止在适配层复制第二套工单阶段比较语义。
 */
@RestController
@RequestMapping("/api/ugc-report")
public class UgcReportController {

    private final UgcReportService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public UgcReportController(UgcReportService service) {
        this.service = service;
    }

    /**
     * 中文说明：创建举报工单。
     * SLA 起算占位：委托 Service 处理，Controller 不计算 SLA。
     */
    @PostMapping("/create")
    public ResponseEntity<UgcReportApiResponse> create(@RequestBody UgcReportApiRequest req) {
        if (req == null) {
            throw new UgcReportException(
                    UgcReportException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        UgcReportService.TicketResult r = service.createTicket(
                req.reporterId(), req.targetContentId(),
                req.reportType(), req.evidenceIds(), req.ruleVersion());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：阶段迁移。
     * 非法跃迁与 SLA 超时由 Service 判定，Controller 仅做 DTO 转换。
     */
    @PostMapping("/transition")
    public ResponseEntity<UgcReportApiResponse> transition(@RequestBody UgcReportService.TransitionRequest req) {
        if (req == null) {
            throw new UgcReportException(
                    UgcReportException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        UgcReportService.TicketResult r = service.transition(
                req.ticketId(), req.toPhase(), req.ruleVersion());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：查询工单（含 SLA 状态与 witness）。
     * SLA 超时 witness 由 Service 查询时按需生成。
     */
    @PostMapping("/query")
    public ResponseEntity<UgcReportApiResponse> query(@RequestBody UgcReportService.QueryRequest req) {
        if (req == null) {
            throw new UgcReportException(
                    UgcReportException.ErrorCode.INVALID_FORMAT,
                    "null request",
                    "req must not be null");
        }
        UgcReportService.TicketResult r = service.queryTicket(
                req.ticketId(), req.ruleVersion());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量导入。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，
     * partialFailures 给出 (index, code, message)。
     */
    @PostMapping("/batch")
    public ResponseEntity<UgcReportBatchApiResponse> batch(@RequestBody UgcReportBatchApiRequest req) {
        if (req == null || req.items() == null) {
            throw new UgcReportException(
                    UgcReportException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        UgcReportService.BatchResult br = service.batchCreate(req.items());
        List<UgcReportApiResponse> results = new ArrayList<>(br.results().size());
        for (UgcReportService.TicketResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new UgcReportBatchApiResponse(
                results, br.partialFailures(), br.success()));
    }

    @ExceptionHandler(UgcReportException.class)
    public ResponseEntity<UgcReportErrorResponse> handle(UgcReportException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_FORMAT -> HttpStatus.BAD_REQUEST;
            case EVIDENCE_MISSING -> HttpStatus.BAD_REQUEST;
            case DUPLICATE_REPORT -> HttpStatus.CONFLICT;
            case ILLEGAL_TRANSITION -> HttpStatus.BAD_REQUEST;
            case SLA_TIMEOUT_BLOCKED -> HttpStatus.BAD_REQUEST;
            case SIZE_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case RULE_VERSION_MISMATCH -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(UgcReportErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private UgcReportApiResponse toResponse(UgcReportService.TicketResult r) {
        return new UgcReportApiResponse(
                r.ticketId(),
                r.reportType(),
                r.reporterId(),
                r.targetContentId(),
                r.evidenceIds(),
                r.takedownPhase(),
                r.slaTier(),
                r.slaRemainingMs(),
                r.slaTimeout(),
                r.createdAtMs(),
                r.witnesses(),
                r.classifyVersion(),
                r.takedownSmVersion(),
                r.slaRuleVersion(),
                r.success());
    }
}
