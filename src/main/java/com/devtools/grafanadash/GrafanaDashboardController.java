package com.devtools.grafanadash;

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
 * Grafana Dashboard 校验对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/遍历/统计/批量单源委托 Service。
 *
 * 与 Prometheus 任务的路径与字段命名空间隔离：
 * - Prometheus：路径 /api/prometheus，使用 promqlId、promqlText 字段
 * - 本 Controller：路径 /api/grafana-dash，使用 dashboardId、dashboardJson 字段
 * - 两者路径与字段命名空间无复用，禁止跨包调用对方端点。
 */
@RestController
@RequestMapping("/api/grafana-dash")
public class GrafanaDashboardController {

    private final GrafanaDashboardService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public GrafanaDashboardController(GrafanaDashboardService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 dashboard 校验。
     * failOnVariableConflict=true 时若检测到重复变量名则整体抛 VARIABLE_CONFLICT（400）。
     */
    @PostMapping("/validate")
    public ResponseEntity<GrafanaDashboardApiResponse> validate(@RequestBody GrafanaDashboardApiRequest req) {
        if (req == null) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.INVALID_JSON,
                    "null request",
                    "req must not be null");
        }
        if (req.dashboardJson() == null) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.INVALID_JSON,
                    "null dashboard JSON",
                    "dashboardJson must not be null");
        }
        String dashboardId = req.dashboardId() != null ? req.dashboardId() : "default";
        GrafanaDashboardApiResponse r = service.validate(
                dashboardId, req.dashboardJson(),
                req.failOnVariableConflictOrDefault(),
                req.warnOnBuiltinVarSilentOrDefault());
        return ResponseEntity.ok(r);
    }

    /**
     * 中文说明：批量校验。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/validate/batch")
    public ResponseEntity<GrafanaDashboardBatchApiResponse> validateBatch(
            @RequestBody GrafanaDashboardBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new GrafanaDashboardException(
                    GrafanaDashboardException.ErrorCode.INVALID_JSON,
                    "null batch",
                    "items must not be null");
        }
        GrafanaDashboardService.BatchResult br = service.validateBatch(batch.items());
        List<GrafanaDashboardApiResponse> results = new ArrayList<>(br.results().size());
        for (GrafanaDashboardApiResponse r : br.results()) {
            results.add(r);
        }
        return ResponseEntity.ok(new GrafanaDashboardBatchApiResponse(results, br.partialFailures()));
    }

    @ExceptionHandler(GrafanaDashboardException.class)
    public ResponseEntity<GrafanaDashboardErrorResponse> handle(GrafanaDashboardException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_JSON -> HttpStatus.BAD_REQUEST;
            case SCHEMA_VALIDATION_FAILED -> HttpStatus.BAD_REQUEST;
            case VARIABLE_CONFLICT -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case UNSUPPORTED_PANEL_TYPE -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(GrafanaDashboardErrorResponse.of(ex));
    }
}
