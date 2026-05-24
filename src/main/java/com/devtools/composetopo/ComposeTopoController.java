package com.devtools.composetopo;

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
 * Docker Compose YAML 服务依赖拓扑对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/图构建/环检测/批量单源委托 Service。
 *
 * 拓扑为建议序而非运行时保证：本服务输出静态分析结果，
 * 不执行 docker compose up，启动顺序受运行时健康检查影响。
 *
 * 路径：/api/compose-topo，字段命名空间独立，禁止跨包复用。
 */
@RestController
@RequestMapping("/api/compose-topo")
public class ComposeTopoController {

    private final ComposeTopoService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public ComposeTopoController(ComposeTopoService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 Compose 拓扑分析。
     * failOnCycle=true 时若检测到 depends_on 环则整体抛 CYCLE_DETECTED（400）。
     * 禁止对循环 depends_on 静默输出合法启动序。
     */
    @PostMapping("/analyze")
    public ResponseEntity<ComposeTopoApiResponse> analyze(@RequestBody ComposeTopoApiRequest req) {
        if (req == null) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.INVALID_YAML,
                    "null request",
                    "req must not be null");
        }
        if (req.composeYaml() == null) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.INVALID_YAML,
                    "null compose yaml",
                    "composeYaml must not be null");
        }
        String composeId = req.composeId() != null ? req.composeId() : "default";
        ComposeTopoApiResponse r = service.analyze(
                composeId, req.composeYaml(), req.includeProfilesOrDefault(), req.failOnCycleOrDefault());
        return ResponseEntity.ok(r);
    }

    /**
     * 中文说明：批量拓扑分析。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/analyze/batch")
    public ResponseEntity<ComposeTopoBatchApiResponse> analyzeBatch(@RequestBody ComposeTopoBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new ComposeTopoException(
                    ComposeTopoException.ErrorCode.INVALID_YAML,
                    "null batch",
                    "items must not be null");
        }
        ComposeTopoService.BatchResult br = service.analyzeBatch(batch.items());
        List<ComposeTopoApiResponse> results = new ArrayList<>(br.results().size());
        results.addAll(br.results());
        boolean success = br.partialFailures().isEmpty();
        return ResponseEntity.ok(new ComposeTopoBatchApiResponse(results, br.partialFailures(), success));
    }

    @ExceptionHandler(ComposeTopoException.class)
    public ResponseEntity<ComposeTopoErrorResponse> handle(ComposeTopoException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_YAML -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case CYCLE_DETECTED -> HttpStatus.BAD_REQUEST;
            case UNKNOWN_SERVICE_REF -> HttpStatus.BAD_REQUEST;
            case EMPTY_SERVICES -> HttpStatus.OK;
            case UNSUPPORTED_CONSTRUCT -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(ComposeTopoErrorResponse.of(ex));
    }
}
