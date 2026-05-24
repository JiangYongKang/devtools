package com.devtools.k8smanifest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

/**
 * Kubernetes 清单解析与校验核心。
 * 职责单源：YAML 多文档切分、JSON Pointer 路径遍历、schema 占位校验、诊断聚合。
 * 禁止在 Controller 或 Service 层复制第二套资源相等语义。
 *
 * 并发批量校验：schema 快照为只读静态常量，解析过程无状态，线程安全。
 *
 * 最坏情况资源数上界：MAX_RESOURCES_PER_MANIFEST，解析阶段已拒绝超限。
 */
public class K8sManifestParser {

    private static final ObjectMapper YAML_MAPPER = new ObjectMapper(new YAMLFactory());
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    /** 中文说明：支持的 apiVersion/kind 组合映射表，锁定 schema 占位版本。 */
    private static final Map<String, Set<String>> SUPPORTED_RESOURCES;

    /** 中文说明：每种资源的必填字段 schema 占位。 */
    private static final Map<String, List<String>> REQUIRED_FIELDS_SCHEMA;

    static {
        Map<String, Set<String>> resources = new LinkedHashMap<>();
        resources.put("v1", new HashSet<>(Arrays.asList(
                "Pod", "Service", "ConfigMap", "Secret", "Namespace",
                "ServiceAccount", "PersistentVolume", "PersistentVolumeClaim"
        )));
        resources.put("apps/v1", new HashSet<>(Arrays.asList(
                "Deployment", "StatefulSet", "DaemonSet", "ReplicaSet"
        )));
        resources.put("batch/v1", new HashSet<>(Arrays.asList("Job", "CronJob")));
        resources.put("networking.k8s.io/v1", new HashSet<>(Arrays.asList("Ingress", "NetworkPolicy")));
        resources.put("rbac.authorization.k8s.io/v1", new HashSet<>(Arrays.asList(
                "Role", "ClusterRole", "RoleBinding", "ClusterRoleBinding"
        )));
        SUPPORTED_RESOURCES = Collections.unmodifiableMap(resources);

        Map<String, List<String>> required = new HashMap<>();
        required.put("Pod", Arrays.asList("/metadata", "/spec"));
        required.put("Deployment", Arrays.asList("/metadata", "/spec", "/spec/replicas", "/spec/selector", "/spec/template"));
        required.put("Service", Arrays.asList("/metadata", "/spec"));
        required.put("ConfigMap", Arrays.asList("/metadata"));
        required.put("Secret", Arrays.asList("/metadata"));
        required.put("Namespace", Arrays.asList("/metadata"));
        required.put("ServiceAccount", Arrays.asList("/metadata"));
        required.put("PersistentVolume", Arrays.asList("/metadata", "/spec"));
        required.put("PersistentVolumeClaim", Arrays.asList("/metadata", "/spec"));
        required.put("StatefulSet", Arrays.asList("/metadata", "/spec", "/spec/replicas", "/spec/selector", "/spec/template"));
        required.put("DaemonSet", Arrays.asList("/metadata", "/spec", "/spec/selector", "/spec/template"));
        required.put("ReplicaSet", Arrays.asList("/metadata", "/spec", "/spec/replicas", "/spec/selector", "/spec/template"));
        required.put("Job", Arrays.asList("/metadata", "/spec", "/spec/template"));
        required.put("CronJob", Arrays.asList("/metadata", "/spec", "/spec/schedule", "/spec/jobTemplate"));
        required.put("Ingress", Arrays.asList("/metadata", "/spec"));
        required.put("NetworkPolicy", Arrays.asList("/metadata", "/spec"));
        required.put("Role", Arrays.asList("/metadata", "/rules"));
        required.put("ClusterRole", Arrays.asList("/metadata", "/rules"));
        required.put("RoleBinding", Arrays.asList("/metadata", "/subjects", "/roleRef"));
        required.put("ClusterRoleBinding", Arrays.asList("/metadata", "/subjects", "/roleRef"));
        REQUIRED_FIELDS_SCHEMA = Collections.unmodifiableMap(required);
    }

    /**
     * 中文说明：解析选项。
     * failOnUnknownKind=true 时 unknown kind 抛 KIND_UNKNOWN，否则记录诊断。
     */
    public record ParseOptions(
            boolean failOnUnknownKind,
            boolean failOnMissingRequired
    ) {
    }

    /**
     * 中文说明：单资源校验结果。
     * 包含资源索引、apiVersion、kind、诊断列表、嵌套深度。
     */
    public record ResourceValidationResult(
            int resourceIndex,
            String apiVersion,
            String kind,
            String name,
            List<Diagnostic> diagnostics,
            int maxDepth,
            boolean isSupported
    ) {
    }

    /**
     * 中文说明：诊断信息。
     * 包含 JSON Pointer 路径、严重级别、消息、缺失必填 witness。
     * severity 分级：ERROR（阻断）/ WARNING（告警），禁止混为同一级别。
     */
    public record Diagnostic(
            String path,
            String severity,
            String code,
            String message,
            String missingField
    ) {
    }

    /**
     * 中文说明：完整解析结果。
     * 包含所有资源校验结果、总资源数、总诊断数。
     */
    public record ParseResult(
            String manifestId,
            List<ResourceValidationResult> resources,
            int totalResources,
            int totalDiagnostics,
            String schemaVersion,
            String schemaCompleteness,
            String schemaConfidence
    ) {
    }

    /**
     * 中文说明：解析清单并执行 schema 占位校验。
     * 多文档 YAML 以 --- 切分，每个文档独立校验。
     * JSON Pointer 格式：RFC 6901，如 /spec/replicas。
     *
     * 最坏情况资源数上界：MAX_RESOURCES_PER_MANIFEST，超过抛 SIZE_REJECTED。
     *
     * @param manifestId 调用方注入的清单标识
     * @param manifestText Kubernetes 清单 YAML/JSON 文本
     * @param options 解析选项
     * @return 解析结果（永不为 null）
     */
    public static ParseResult parse(String manifestId, String manifestText, ParseOptions options) {
        if (manifestText == null) {
            throw new K8sManifestException(
                    K8sManifestException.ErrorCode.INVALID_MANIFEST,
                    "null manifest",
                    "manifestText must not be null");
        }

        if (manifestText.length() > K8sManifestLimits.MAX_MANIFEST_BYTES) {
            throw new K8sManifestException(
                    K8sManifestException.ErrorCode.SIZE_REJECTED,
                    "manifest too large",
                    "max=" + K8sManifestLimits.MAX_MANIFEST_BYTES + ", actual=" + manifestText.length());
        }

        List<JsonNode> documents = splitMultiDocument(manifestText);

        if (!manifestText.trim().isEmpty() && documents.isEmpty()) {
            throw new K8sManifestException(
                    K8sManifestException.ErrorCode.INVALID_MANIFEST,
                    "no valid resources found",
                    "manifest contains no valid Kubernetes resource objects");
        }

        if (documents.size() > K8sManifestLimits.MAX_RESOURCES_PER_MANIFEST) {
            throw new K8sManifestException(
                    K8sManifestException.ErrorCode.SIZE_REJECTED,
                    "too many resources",
                    "max=" + K8sManifestLimits.MAX_RESOURCES_PER_MANIFEST + ", actual=" + documents.size());
        }

        List<ResourceValidationResult> results = new ArrayList<>();
        int totalDiagnostics = 0;

        for (int i = 0; i < documents.size(); i++) {
            JsonNode doc = documents.get(i);
            if (doc == null || doc.isNull() || doc.isEmpty()) {
                continue;
            }
            ResourceValidationResult result = validateResource(i, doc, options);
            results.add(result);
            totalDiagnostics += result.diagnostics().size();
        }

        List<ResourceValidationResult> sortedResults = sortResults(results);

        return new ParseResult(
                manifestId,
                Collections.unmodifiableList(sortedResults),
                documents.size(),
                totalDiagnostics,
                K8sManifestLimits.SCHEMA_VERSION,
                K8sManifestLimits.SCHEMA_COMPLETENESS,
                K8sManifestLimits.SCHEMA_CONFIDENCE
        );
    }

    /**
     * 中文说明：多文档 YAML 以 --- 切分。
     * 支持开头的 --- 和文档间的 ---，忽略空文档。
     * Kubernetes 资源必须是 Object 类型，纯字符串/数字等视为无效。
     */
    private static List<JsonNode> splitMultiDocument(String manifestText) {
        List<JsonNode> documents = new ArrayList<>();
        String[] parts = manifestText.split("(?m)^---\\s*$");

        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                JsonNode node = YAML_MAPPER.readTree(trimmed);
                if (node != null && !node.isNull() && node.isObject() && !node.isEmpty()) {
                    documents.add(node);
                } else if (node != null && !node.isNull() && node.isObject() && node.isEmpty()) {
                    throw new K8sManifestException(
                            K8sManifestException.ErrorCode.INVALID_MANIFEST,
                            "invalid manifest: empty object",
                            "expected non-empty object");
                } else if (node != null && !node.isNull()) {
                    throw new K8sManifestException(
                            K8sManifestException.ErrorCode.INVALID_MANIFEST,
                            "invalid manifest: not an object",
                            "expected object but got: " + node.getNodeType());
                }
            } catch (JsonProcessingException ex) {
                try {
                    JsonNode node = JSON_MAPPER.readTree(trimmed);
                    if (node != null && !node.isNull() && node.isObject() && !node.isEmpty()) {
                        documents.add(node);
                    } else if (node != null && !node.isNull() && node.isObject() && node.isEmpty()) {
                        throw new K8sManifestException(
                                K8sManifestException.ErrorCode.INVALID_MANIFEST,
                                "invalid manifest: empty object",
                                "expected non-empty object");
                    } else if (node != null && !node.isNull()) {
                        throw new K8sManifestException(
                                K8sManifestException.ErrorCode.INVALID_MANIFEST,
                                "invalid manifest: not an object",
                                "expected object but got: " + node.getNodeType());
                    }
                } catch (JsonProcessingException ex2) {
                    throw new K8sManifestException(
                            K8sManifestException.ErrorCode.INVALID_MANIFEST,
                            "invalid YAML/JSON",
                            "parse error: " + ex.getMessage());
                }
            }
        }

        return documents;
    }

    /**
     * 中文说明：校验单个资源。
     * 执行 apiVersion/kind 组合检查、必填字段校验、嵌套深度检查。
     */
    private static ResourceValidationResult validateResource(int index, JsonNode resource, ParseOptions options) {
        List<Diagnostic> diagnostics = new ArrayList<>();

        String apiVersion = resource.has("apiVersion") ? resource.get("apiVersion").asText() : "";
        String kind = resource.has("kind") ? resource.get("kind").asText() : "";
        String name = resource.has("metadata") && resource.get("metadata").has("name")
                ? resource.get("metadata").get("name").asText() : "";

        int maxDepth = calculateMaxDepth(resource, 0);
        if (maxDepth > K8sManifestLimits.MAX_NESTING_DEPTH) {
            diagnostics.add(new Diagnostic(
                    "/",
                    "ERROR",
                    "DEPTH_EXCEEDED",
                    "nesting depth exceeds limit: " + maxDepth + " > " + K8sManifestLimits.MAX_NESTING_DEPTH,
                    null
            ));
        }

        boolean isSupported = isSupportedResource(apiVersion, kind);

        if (apiVersion.isEmpty()) {
            diagnostics.add(new Diagnostic(
                    "/apiVersion",
                    "ERROR",
                    "MISSING_REQUIRED",
                    "apiVersion is required",
                    "/apiVersion"
            ));
        }

        if (kind.isEmpty()) {
            diagnostics.add(new Diagnostic(
                    "/kind",
                    "ERROR",
                    "MISSING_REQUIRED",
                    "kind is required",
                    "/kind"
            ));
        }

        if (!isSupported && !kind.isEmpty()) {
            String message = "unsupported resource: apiVersion=" + apiVersion + ", kind=" + kind;
            if (options.failOnUnknownKind()) {
                throw new K8sManifestException(
                        K8sManifestException.ErrorCode.KIND_UNKNOWN,
                        message,
                        "resourceIndex=" + index + ", apiVersion=" + apiVersion + ", kind=" + kind);
            }
            diagnostics.add(new Diagnostic(
                    "/kind",
                    "ERROR",
                    "KIND_UNKNOWN",
                    message,
                    null
            ));
        }

        if (isSupported) {
            List<String> requiredFields = REQUIRED_FIELDS_SCHEMA.getOrDefault(kind, Collections.emptyList());
            for (String requiredPath : requiredFields) {
                if (!pathExists(resource, requiredPath)) {
                    diagnostics.add(new Diagnostic(
                            requiredPath,
                            "ERROR",
                            "MISSING_REQUIRED",
                            "missing required field: " + requiredPath,
                            requiredPath
                    ));
                }
            }
        }

        return new ResourceValidationResult(
                index,
                apiVersion,
                kind,
                name,
                Collections.unmodifiableList(diagnostics),
                maxDepth,
                isSupported
        );
    }

    /**
     * 中文说明：检查 apiVersion/kind 组合是否在支持列表中。
     */
    private static boolean isSupportedResource(String apiVersion, String kind) {
        Set<String> kinds = SUPPORTED_RESOURCES.get(apiVersion);
        return kinds != null && kinds.contains(kind);
    }

    /**
     * 中文说明：JSON Pointer 路径存在性检查。
     * 路径格式：RFC 6901，如 /spec/replicas。
     */
    private static boolean pathExists(JsonNode node, String pointerPath) {
        if (pointerPath == null || pointerPath.isEmpty() || "/".equals(pointerPath)) {
            return true;
        }
        String[] parts = pointerPath.substring(1).split("/");
        JsonNode current = node;
        for (String part : parts) {
            if (current == null) {
                return false;
            }
            if (current.isObject()) {
                current = current.get(part);
            } else if (current.isArray()) {
                try {
                    int idx = Integer.parseInt(part);
                    current = current.get(idx);
                } catch (NumberFormatException ex) {
                    return false;
                }
            } else {
                return false;
            }
        }
        return current != null && !current.isNull();
    }

    /**
     * 中文说明：计算 JSON 节点的最大嵌套深度。
     * 深度超限用于防止栈递归与 DoS 攻击。
     */
    private static int calculateMaxDepth(JsonNode node, int currentDepth) {
        if (node == null || node.isValueNode()) {
            return currentDepth;
        }
        if (currentDepth > K8sManifestLimits.MAX_NESTING_DEPTH) {
            return currentDepth;
        }
        int maxChildDepth = currentDepth;
        if (node.isObject() || node.isArray()) {
            for (JsonNode child : node) {
                int childDepth = calculateMaxDepth(child, currentDepth + 1);
                if (childDepth > maxChildDepth) {
                    maxChildDepth = childDepth;
                }
            }
        }
        return maxChildDepth;
    }

    /**
     * 中文说明：诊断结果确定排序。
     * 按资源索引升序，同一资源内按路径字典序、严重级别（ERROR 先于 WARNING）排序。
     * 相同清单与 schema 版本下诊断列表确定排序，便于 CI 与审计对齐。
     */
    private static List<ResourceValidationResult> sortResults(List<ResourceValidationResult> results) {
        List<ResourceValidationResult> sorted = new ArrayList<>(results);
        sorted.sort((a, b) -> Integer.compare(a.resourceIndex(), b.resourceIndex()));

        for (int i = 0; i < sorted.size(); i++) {
            ResourceValidationResult r = sorted.get(i);
            List<Diagnostic> sortedDiagnostics = new ArrayList<>(r.diagnostics());
            sortedDiagnostics.sort((d1, d2) -> {
                int pathCmp = d1.path().compareTo(d2.path());
                if (pathCmp != 0) {
                    return pathCmp;
                }
                int severityCmp = severityOrder(d1.severity()) - severityOrder(d2.severity());
                if (severityCmp != 0) {
                    return severityCmp;
                }
                return d1.code().compareTo(d2.code());
            });
            sorted.set(i, new ResourceValidationResult(
                    r.resourceIndex(),
                    r.apiVersion(),
                    r.kind(),
                    r.name(),
                    Collections.unmodifiableList(sortedDiagnostics),
                    r.maxDepth(),
                    r.isSupported()
            ));
        }

        return sorted;
    }

    private static int severityOrder(String severity) {
        return switch (severity) {
            case "ERROR" -> 0;
            case "WARNING" -> 1;
            default -> 2;
        };
    }

    /**
     * 中文说明：获取支持的资源类型表。
     * 用于 DOC 与 API 元数据输出。
     */
    public static Map<String, Set<String>> getSupportedResources() {
        return SUPPORTED_RESOURCES;
    }
}
