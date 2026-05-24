package com.devtools.k8smanifest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * Kubernetes 清单校验服务。
 * 职责单源：委托 K8sManifestParser 执行 YAML 解析、路径遍历、schema 占位校验、诊断聚合。
 * 禁止在 Controller 或适配层复制第二套资源相等语义。
 *
 * 并发批量校验：schema 快照为只读静态常量，本服务为无状态 Spring Bean，输入只读，不做持久化，线程安全。
 *
 * 与其他任务包职责差异：
 * - 本任务专注 Kubernetes 清单静态校验，不连接真实 apiserver
 * - 禁止跨包复写核心逻辑
 */
@Service
public class K8sManifestService {

    /**
     * 中文说明：单条清单校验入口。
     * 委托 K8sManifestParser 完成解析与校验。
     * 相同清单与 schema 版本下诊断列表确定排序（便于发布闸门对齐）。
     *
     * 最坏情况资源数上界：MAX_RESOURCES_PER_MANIFEST，解析阶段已拒绝超限。
     *
     * @param manifestId 调用方注入的清单标识
     * @param manifestText Kubernetes 清单 YAML/JSON 文本
     * @param failOnUnknownKind true 时 unknown kind 抛 KIND_UNKNOWN
     * @param failOnMissingRequired true 时缺失必填抛 SCHEMA_VALIDATION_FAILED
     * @return 校验结果（永不为 null）
     */
    public K8sManifestApiResponse validate(
            String manifestId, String manifestText, boolean failOnUnknownKind, boolean failOnMissingRequired) {
        K8sManifestParser.ParseOptions options = new K8sManifestParser.ParseOptions(
                failOnUnknownKind, failOnMissingRequired);
        K8sManifestParser.ParseResult parseResult = K8sManifestParser.parse(manifestId, manifestText, options);
        return toResponse(parseResult);
    }

    /**
     * 中文说明：基于已解析的 ParseResult 转换为响应。
     * 用于单测直接构造 ParseResult 时复用，避免重复解析。
     */
    public K8sManifestApiResponse validateParsed(K8sManifestParser.ParseResult parseResult) {
        return toResponse(parseResult);
    }

    /**
     * 中文说明：批量校验。
     * 对每个请求独立调用 validate；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读 schema 快照，不做写操作，结果顺序稳定（与输入顺序一致）。
     *
     * 批量条数上界：MAX_BATCH_ITEMS，超过直接抛 SIZE_REJECTED。
     */
    public BatchResult validateBatch(List<K8sManifestApiRequest> items) {
        if (items == null) {
            throw new K8sManifestException(
                    K8sManifestException.ErrorCode.INVALID_MANIFEST,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > K8sManifestLimits.MAX_BATCH_ITEMS) {
            throw new K8sManifestException(
                    K8sManifestException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + K8sManifestLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<K8sManifestApiResponse> results = new ArrayList<>(items.size());
        List<K8sManifestBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            K8sManifestApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new K8sManifestBatchApiResponse.BatchFailure(
                        i,
                        K8sManifestException.ErrorCode.INVALID_MANIFEST.name(),
                        "null item"));
                continue;
            }
            try {
                String manifestId = r.manifestId() != null ? r.manifestId() : "manifest-" + i;
                results.add(validate(manifestId, r.manifest(), r.failOnUnknownKindOrDefault(), r.failOnMissingRequiredOrDefault()));
            } catch (K8sManifestException ex) {
                results.add(null);
                failures.add(new K8sManifestBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：将解析结果转换为 API 响应。
     * 单源转换逻辑，禁止在别处复制。
     */
    private K8sManifestApiResponse toResponse(K8sManifestParser.ParseResult parseResult) {
        List<K8sManifestApiResponse.ResourceResult> resources = new ArrayList<>();
        boolean hasError = false;

        for (K8sManifestParser.ResourceValidationResult r : parseResult.resources()) {
            List<K8sManifestApiResponse.Diagnostic> diagnostics = new ArrayList<>();
            for (K8sManifestParser.Diagnostic d : r.diagnostics()) {
                diagnostics.add(new K8sManifestApiResponse.Diagnostic(
                        d.path(), d.severity(), d.code(), d.message(), d.missingField()));
                if ("ERROR".equals(d.severity())) {
                    hasError = true;
                }
            }
            resources.add(new K8sManifestApiResponse.ResourceResult(
                    r.resourceIndex(), r.apiVersion(), r.kind(), r.name(),
                    r.isSupported(), r.maxDepth(), Collections.unmodifiableList(diagnostics)));
        }

        return new K8sManifestApiResponse(
                parseResult.manifestId(),
                parseResult.schemaVersion(),
                parseResult.schemaCompleteness(),
                parseResult.schemaConfidence(),
                K8sManifestLimits.VALIDATION_RULES_VERSION,
                parseResult.totalResources(),
                parseResult.totalDiagnostics(),
                Collections.unmodifiableList(resources),
                !hasError && parseResult.totalResources() > 0
        );
    }

    /**
     * 中文说明：批量校验结果。
     * 与 K8sManifestBatchApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record BatchResult(
            List<K8sManifestApiResponse> results,
            List<K8sManifestBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
