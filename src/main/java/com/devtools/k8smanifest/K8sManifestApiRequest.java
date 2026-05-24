package com.devtools.k8smanifest;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Kubernetes 清单校验 HTTP 请求体。
 * 字段命名空间与其他任务包无复写，禁止跨包复写字段命名。
 *
 * 与其他任务包职责差异：
 * - 本任务：输入 Kubernetes 清单，输出校验诊断（校验方向）
 * - 禁止跨包调用核心逻辑
 */
public record K8sManifestApiRequest(
        @JsonProperty("manifestId") String manifestId,
        @JsonProperty("manifest") JsonNode manifestNode,
        @JsonProperty("failOnUnknownKind") Boolean failOnUnknownKind,
        @JsonProperty("failOnMissingRequired") Boolean failOnMissingRequired
) {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 中文说明：failOnUnknownKind 默认值：true（禁止 unknown kind 阻断）。
     * 禁止对 unknown kind 静默通过，须显式抛错或记录 ERROR 级诊断。
     */
    public boolean failOnUnknownKindOrDefault() {
        return failOnUnknownKind == null || failOnUnknownKind;
    }

    /**
     * 中文说明：failOnMissingRequired 默认值：false（仅记录诊断不阻断）。
     */
    public boolean failOnMissingRequiredOrDefault() {
        return failOnMissingRequired != null && failOnMissingRequired;
    }

    /**
     * 中文说明：将清单转换为字符串形式。
     * 支持两种输入格式：JSON 对象或 JSON 字符串。
     */
    public String manifest() {
        if (manifestNode == null) {
            return null;
        }
        if (manifestNode.isTextual()) {
            return manifestNode.asText();
        }
        try {
            return MAPPER.writeValueAsString(manifestNode);
        } catch (JsonProcessingException ex) {
            return manifestNode.toString();
        }
    }

    /**
     * 中文说明：从 String 清单创建请求对象。
     * 方便测试代码直接使用字符串清单。
     */
    public static K8sManifestApiRequest fromStringManifest(
            String manifestId, String manifestText, Boolean failOnUnknownKind, Boolean failOnMissingRequired) {
        return new K8sManifestApiRequest(manifestId, MAPPER.getNodeFactory().textNode(manifestText), failOnUnknownKind, failOnMissingRequired);
    }
}
