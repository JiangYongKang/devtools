package com.devtools.jenkinsfile;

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
 * Jenkinsfile 解析对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/扫描/统计/批量单源委托 Service。
 *
 * 路径命名空间与其他任务无复写：
 * - 路径 /api/jenkinsfile
 * - 使用 fileId/jenkinsfile/maskCredentials 字段
 */
@RestController
@RequestMapping("/api/jenkinsfile")
public class JenkinsfileController {

    private final JenkinsfileService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public JenkinsfileController(JenkinsfileService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 Jenkinsfile 解析。
     * 未闭合大括号或语法错误时整体抛 PARSE_FAILURE（400）。
     */
    @PostMapping("/parse")
    public ResponseEntity<JenkinsfileApiResponse> parse(@RequestBody JenkinsfileApiRequest req) {
        if (req == null) {
            throw new JenkinsfileException(
                    JenkinsfileException.ErrorCode.PARSE_FAILURE,
                    "null request",
                    "req must not be null");
        }
        if (req.jenkinsfile() == null) {
            throw new JenkinsfileException(
                    JenkinsfileException.ErrorCode.PARSE_FAILURE,
                    "null jenkinsfile",
                    "jenkinsfile must not be null");
        }
        String fileId = req.fileId() != null ? req.fileId() : "default";
        JenkinsfileApiResponse r = service.parse(
                fileId, req.jenkinsfile(), req.maskCredentialsOrDefault());
        return ResponseEntity.ok(r);
    }

    /**
     * 中文说明：批量解析。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message, lineNumber)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/parse/batch")
    public ResponseEntity<JenkinsfileBatchApiResponse> parseBatch(
            @RequestBody JenkinsfileBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new JenkinsfileException(
                    JenkinsfileException.ErrorCode.PARSE_FAILURE,
                    "null batch",
                    "items must not be null");
        }
        JenkinsfileService.BatchResult br = service.parseBatch(batch.items());
        List<JenkinsfileApiResponse> results = new ArrayList<>(br.results().size());
        for (JenkinsfileApiResponse r : br.results()) {
            results.add(r);
        }
        boolean success = br.partialFailures().isEmpty();
        return ResponseEntity.ok(new JenkinsfileBatchApiResponse(results, br.partialFailures(), success));
    }

    @ExceptionHandler(JenkinsfileException.class)
    public ResponseEntity<JenkinsfileErrorResponse> handle(JenkinsfileException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case PARSE_FAILURE -> HttpStatus.BAD_REQUEST;
            case PARALLEL_DEPTH_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case STAGE_COUNT_EXCEEDED -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(JenkinsfileErrorResponse.of(ex));
    }
}
