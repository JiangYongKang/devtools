package com.devtools.composetopo;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Docker Compose YAML 服务依赖拓扑 HTTP 请求体。
 * 字段命名空间与其他任务无复写。
 *
 * 职责：仅为 HTTP 层参数适配，核心解析逻辑委托 Parser。
 */
public record ComposeTopoApiRequest(
        @JsonProperty("composeId") String composeId,
        @JsonProperty("composeYaml") JsonNode composeYamlNode,
        @JsonProperty("includeProfiles") Boolean includeProfiles,
        @JsonProperty("failOnCycle") Boolean failOnCycle
) {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 中文说明：includeProfiles 默认值：false（profiles 仅占位不影响边）。
     * 与 ComposeTopoLimits.PARSE_PROFILES_PLACEHOLDER 策略对齐：
     * 记录 profiles 字段但默认不参与依赖边计算。
     */
    public boolean includeProfilesOrDefault() {
        return includeProfiles != null && includeProfiles;
    }

    /**
     * 中文说明：failOnCycle 默认值：true（检测到循环依赖直接抛出异常）。
     * 禁止对循环 depends_on 静默输出合法启动序，必须显式失败。
     */
    public boolean failOnCycleOrDefault() {
        return failOnCycle == null || failOnCycle;
    }

    /**
     * 中文说明：将 Compose YAML 转换为字符串形式。
     * 支持两种输入格式：JSON 对象包装的字符串或直接字符串。
     */
    public String composeYaml() {
        if (composeYamlNode == null) {
            return null;
        }
        if (composeYamlNode.isTextual()) {
            return composeYamlNode.asText();
        }
        try {
            return MAPPER.writeValueAsString(composeYamlNode);
        } catch (JsonProcessingException ex) {
            return composeYamlNode.toString();
        }
    }

    /**
     * 中文说明：从 String YAML 创建请求对象。
     * 方便测试代码直接使用字符串 YAML。
     */
    public static ComposeTopoApiRequest fromStringYaml(
            String composeId, String yamlText, Boolean includeProfiles, Boolean failOnCycle) {
        return new ComposeTopoApiRequest(
                composeId,
                MAPPER.getNodeFactory().textNode(yamlText),
                includeProfiles,
                failOnCycle);
    }
}
