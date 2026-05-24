package com.devtools.helmvalues;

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
 * Helm Values 合并对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/合并/冲突检测/批量单源委托 Service。
 *
 * 与其他任务包的职责差异：
 * - 本任务路径 /api/helm-values，使用 baseValues/overlayValues 字段
 * - 专注 Helm values YAML 深度合并与冲突检测
 * - 禁止跨包调用对方端点，禁止跨包复写字段命名空间
 */
@RestController
@RequestMapping("/api/helm-values")
public class HelmValuesController {

    private final HelmValuesService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public HelmValuesController(HelmValuesService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条 values 合并。
     * failOnTypeConflict=true 时类型冲突抛出 TYPE_CONFLICT（400）。
     * 空 overlay 返回显式 EMPTY_OVERLAY 空态码，不静默返回 base。
     */
    @PostMapping("/merge")
    public ResponseEntity<HelmValuesApiResponse> merge(@RequestBody HelmValuesApiRequest req) {
        if (req == null) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.INVALID_YAML,
                    "null request",
                    "req must not be null"
            );
        }
        if (req.baseValues() == null) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.INVALID_YAML,
                    "null base values",
                    "baseValues must not be null"
            );
        }
        HelmValuesApiResponse r = service.merge(req);
        return ResponseEntity.ok(r);
    }

    /**
     * 中文说明：批量合并。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, keyPath, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/merge/batch")
    public ResponseEntity<HelmValuesBatchApiResponse> mergeBatch(@RequestBody HelmValuesBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.INVALID_YAML,
                    "null batch",
                    "items must not be null"
            );
        }
        HelmValuesService.BatchResult br = service.mergeBatch(batch.items());
        List<HelmValuesApiResponse> results = new ArrayList<>(br.results().size());
        for (HelmValuesApiResponse r : br.results()) {
            results.add(r);
        }
        boolean success = br.partialFailures().isEmpty();
        return ResponseEntity.ok(new HelmValuesBatchApiResponse(results, br.partialFailures(), success));
    }

    @ExceptionHandler(HelmValuesException.class)
    public ResponseEntity<HelmValuesErrorResponse> handle(HelmValuesException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_YAML -> HttpStatus.BAD_REQUEST;
            case DEPTH_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case KEY_COUNT_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case TYPE_CONFLICT -> HttpStatus.BAD_REQUEST;
            case ARRAY_CONFLICT -> HttpStatus.BAD_REQUEST;
            case EMPTY_OVERLAY -> HttpStatus.OK;
        };
        return ResponseEntity.status(status).body(HelmValuesErrorResponse.of(ex));
    }
}
