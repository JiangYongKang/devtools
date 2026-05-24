package com.devtools.ghactions;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * GitHub Actions Workflow 摘要 HTTP 请求体。
 * 支持两种 workflow 输入格式：YAML 字符串或已解析的 JSON 对象。
 *
 * 静态图 disclaimer：本工具执行静态 needs 分析而非运行队列真值，
 * 不连接 GitHub API，环检测基于 YAML 文本解析结果。
 */
public record GhActionsApiRequest(
        @JsonProperty("workflowId") String workflowId,
        @JsonProperty("workflow") JsonNode workflowNode,
        @JsonProperty("maskSecrets") Boolean maskSecrets,
        @JsonProperty("failOnCycle") Boolean failOnCycle
) {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 中文说明：maskSecrets 默认值：true（默认对 secrets 上下文掩码）。
     * secrets 掩码策略：将 ${{ secrets.* }} 替换为 [SECURE]，禁止明文回显。
     */
    public boolean maskSecretsOrDefault() {
        return maskSecrets == null || maskSecrets;
    }

    /**
     * 中文说明：failOnCycle 默认值：false（默认仅记录环 witness 不阻断）。
     * true 时检测到 needs 环即抛 NEEDS_CYCLE 异常。
     */
    public boolean failOnCycleOrDefault() {
        return failOnCycle != null && failOnCycle;
    }

    /**
     * 中文说明：将 workflow 转换为字符串形式。
     * 支持两种输入格式：YAML 字符串或 JSON 对象（已预解析）。
     */
    public String workflowYaml() {
        if (workflowNode == null) {
            return null;
        }
        if (workflowNode.isTextual()) {
            return workflowNode.asText();
        }
        try {
            return MAPPER.writeValueAsString(workflowNode);
        } catch (JsonProcessingException ex) {
            return workflowNode.toString();
        }
    }

    /**
     * 中文说明：从 YAML 字符串创建请求对象。
     * 方便测试代码直接使用 YAML 字符串 workflow。
     */
    public static GhActionsApiRequest fromStringYaml(
            String workflowId, String yamlText, Boolean maskSecrets, Boolean failOnCycle) {
        return new GhActionsApiRequest(
                workflowId,
                MAPPER.getNodeFactory().textNode(yamlText),
                maskSecrets,
                failOnCycle
        );
    }
}
