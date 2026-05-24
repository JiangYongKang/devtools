package com.devtools.dagsched;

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
 * DAG 调度治理对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/分层/环检测单源委托 Service。
 *
 * 本任务仅基于文本依赖生成时间表占位，不提交或触发真实作业。
 * 禁止在 Controller 复制第二套节点相等语义或分层逻辑。
 *
 * 与其他任务的边界：
 * - 与任务 123 真实 Airflow 联调：本服务不连接调度器，仅做静态分析。
 * - 与任务 079 全文检索：命名空间独立，不交叉读取。
 */
@RestController
@RequestMapping("/api/dag-sched")
public class DagSchedController {

    private final DagSchedService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public DagSchedController(DagSchedService service) {
        this.service = service;
    }

    /**
     * 中文说明：单 DAG 调度分析。
     * failOnCycle=true 时遇环整体抛出异常（400）；false 时返回 hasCycle=true 附 witness。
     */
    @PostMapping("/analyze")
    public ResponseEntity<DagSchedApiResponse> analyze(@RequestBody DagSchedApiRequest req) {
        if (req == null) {
            throw new DagSchedException(
                    DagSchedException.ErrorCode.NULL_INPUT,
                    "null request",
                    "req must not be null");
        }
        DagSchedService.AnalysisResult r = service.analyze(
                req.dagId(),
                req.depText(),
                req.nodeDurationsMinutes(),
                req.failOnCycle());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量 DAG 分析。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/analyze/batch")
    public ResponseEntity<DagSchedBatchApiResponse> analyzeBatch(@RequestBody DagSchedBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new DagSchedException(
                    DagSchedException.ErrorCode.NULL_INPUT,
                    "null batch",
                    "items must not be null");
        }
        DagSchedService.BatchResult br = service.analyzeBatch(batch.items());
        List<DagSchedApiResponse> results = new ArrayList<>(br.results().size());
        for (DagSchedService.AnalysisResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new DagSchedBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(DagSchedException.class)
    public ResponseEntity<DagSchedErrorResponse> handle(DagSchedException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_DEP_SYNTAX -> HttpStatus.BAD_REQUEST;
            case CYCLE_DETECTED -> HttpStatus.BAD_REQUEST;
            case ILLEGAL_NODE_REF -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case NULL_INPUT -> HttpStatus.BAD_REQUEST;
            case INVALID_NODE_NAME -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(DagSchedErrorResponse.of(ex, null));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     * 禁止在此处复制节点相等语义或分层逻辑。
     */
    private DagSchedApiResponse toResponse(DagSchedService.AnalysisResult r) {
        return new DagSchedApiResponse(
                r.dagId(),
                r.depSyntaxVersion(),
                r.topoVersion(),
                r.scheduleVersion(),
                r.emptyDag(),
                r.hasCycle(),
                r.nodeCount(),
                r.edgeCount(),
                r.tierCount(),
                r.topoTiers(),
                r.criticalPath(),
                r.cycleWitness(),
                r.illegalRefs(),
                r.truncated(),
                r.tieBreakerKey(),
                r.success());
    }
}
