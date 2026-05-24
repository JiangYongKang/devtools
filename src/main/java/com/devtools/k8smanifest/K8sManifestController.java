package com.devtools.k8smanifest;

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
 * Kubernetes 清单校验对外门面。
 * 职责仅为 HTTP 参数校验、DTO 转换、异常映射；解析/遍历/校验/批量单源委托 Service。
 *
 * 与其他任务包的差异：
 * - 本 Controller 路径 /api/k8s-manifest，使用 manifest/manifestId 字段
 * - 字段命名空间独立，禁止跨包调用对方端点
 */
@RestController
@RequestMapping("/api/k8s-manifest")
public class K8sManifestController {

    private final K8sManifestService service;

    /** 中文说明：构造注入，不做静态单例，便于单元测试替换。 */
    public K8sManifestController(K8sManifestService service) {
        this.service = service;
    }

    /**
     * 中文说明：单条清单校验。
     * failOnUnknownKind=true 时若检测到未知 kind 则整体抛 KIND_UNKNOWN（400）。
     */
    @PostMapping("/validate")
    public ResponseEntity<K8sManifestApiResponse> validate(@RequestBody K8sManifestApiRequest req) {
        if (req == null) {
            throw new K8sManifestException(
                    K8sManifestException.ErrorCode.INVALID_MANIFEST,
                    "null request",
                    "req must not be null");
        }
        if (req.manifest() == null) {
            throw new K8sManifestException(
                    K8sManifestException.ErrorCode.INVALID_MANIFEST,
                    "null manifest",
                    "manifest must not be null");
        }
        String manifestId = req.manifestId() != null ? req.manifestId() : "default";
        K8sManifestApiResponse r = service.validate(
                manifestId, req.manifest(), req.failOnUnknownKindOrDefault(), req.failOnMissingRequiredOrDefault());
        return ResponseEntity.ok(r);
    }

    /**
     * 中文说明：批量校验。
     * 部分失败时 results 与 items 等长，失败项以 null 占位，partialFailures 给出 (index, code, message)。
     * 整体 success=true 当且仅当无失败项。
     */
    @PostMapping("/validate/batch")
    public ResponseEntity<K8sManifestBatchApiResponse> validateBatch(@RequestBody K8sManifestBatchApiRequest batch) {
        if (batch == null || batch.items() == null) {
            throw new K8sManifestException(
                    K8sManifestException.ErrorCode.INVALID_MANIFEST,
                    "null batch",
                    "items must not be null");
        }
        K8sManifestService.BatchResult br = service.validateBatch(batch.items());
        List<K8sManifestApiResponse> results = new ArrayList<>(br.results().size());
        for (K8sManifestApiResponse r : br.results()) {
            results.add(r);
        }
        boolean success = br.partialFailures().isEmpty();
        return ResponseEntity.ok(new K8sManifestBatchApiResponse(results, br.partialFailures(), success));
    }

    @ExceptionHandler(K8sManifestException.class)
    public ResponseEntity<K8sManifestErrorResponse> handle(K8sManifestException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_MANIFEST -> HttpStatus.BAD_REQUEST;
            case DEPTH_EXCEEDED -> HttpStatus.BAD_REQUEST;
            case SIZE_REJECTED -> HttpStatus.PAYLOAD_TOO_LARGE;
            case KIND_UNKNOWN -> HttpStatus.BAD_REQUEST;
            case SCHEMA_VALIDATION_FAILED -> HttpStatus.BAD_REQUEST;
            case UNSUPPORTED_FIELD -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(K8sManifestErrorResponse.of(ex));
    }
}
