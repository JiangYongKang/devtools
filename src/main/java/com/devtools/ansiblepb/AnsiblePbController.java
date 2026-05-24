package com.devtools.ansiblepb;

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
 * Ansible Playbook 摘要对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/摘要/展平/循环检测单源委托 Service。
 *
 * 与其他任务端点的差异已在 DOC 重申：
 * - 本任务端点 /api/ansible-pb/summarize，接受 playbookYaml + includedFiles
 * - 其他任务命名空间独立，禁止跨包复写
 *
 * 真实 Ansible Tower 联调写在 DOC，本服务不做实际 Tower API 调用。
 */
@RestController
@RequestMapping("/api/ansible-pb")
public class AnsiblePbController {

    private final AnsiblePbService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public AnsiblePbController(AnsiblePbService service) {
        this.service = service;
    }

    /**
     * 中文说明：单 playbook 摘要。
     * failOnError=true 时若存在 ERROR 级别诊断则整体抛出异常（400）。
     */
    @PostMapping("/summarize")
    public ResponseEntity<AnsiblePbApiResponse> summarize(@RequestBody AnsiblePbApiRequest req) {
        if (req == null) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.INVALID_YAML,
                    "null request",
                    "req must not be null");
        }
        AnsiblePbService.SummaryResult r = service.summarize(
                req.playbookId(),
                req.playbookYaml(),
                req.includedFiles(),
                req.failOnError());
        return ResponseEntity.ok(toResponse(r));
    }

    /**
     * 中文说明：批量摘要。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/summarize/batch")
    public ResponseEntity<AnsiblePbBatchApiResponse> summarizeBatch(@RequestBody AnsiblePbBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.INVALID_YAML,
                    "null batch",
                    "items must not be null");
        }
        AnsiblePbService.BatchResult br = service.summarizeBatch(batch.items());
        List<AnsiblePbApiResponse> results = new ArrayList<>(br.results().size());
        for (AnsiblePbService.SummaryResult r : br.results()) {
            results.add(r == null ? null : toResponse(r));
        }
        return ResponseEntity.ok(new AnsiblePbBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(AnsiblePbException.class)
    public ResponseEntity<AnsiblePbErrorResponse> handle(AnsiblePbException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_YAML, PARSE_FAILED, MISSING_REQUIRED_FIELD, INCLUDE_LOOP, INCLUDE_DEPTH_EXCEEDED, TOO_MANY_PLAYS, TOO_MANY_TASKS -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED, BATCH_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(AnsiblePbErrorResponse.of(ex));
    }

    /**
     * 中文说明：Service 结果 → HTTP 响应体转换；不做语义变更。
     */
    private AnsiblePbApiResponse toResponse(AnsiblePbService.SummaryResult r) {
        return new AnsiblePbApiResponse(
                r.playbookId(),
                r.moduleTableVersion(),
                r.summaryVersion(),
                r.playCount(),
                r.totalTaskCount(),
                r.handlerCount(),
                r.truncatedTaskCount(),
                r.playSummaries(),
                r.flatTasks(),
                r.moduleStats(),
                r.handlerEdges(),
                r.includeWitnesses(),
                r.diagnostics(),
                r.success());
    }
}
