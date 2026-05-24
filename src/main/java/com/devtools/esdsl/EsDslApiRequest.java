package com.devtools.esdsl;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Elasticsearch Query DSL 摘要 HTTP 请求体。
 * 字段命名空间与任务 079（ftquery）、183（nosql-layout）无复写：
 * - 079 使用 root/dialect 字段，本任务使用 dsl/dslId/failOnScript 字段。
 * - 183 使用 documents/layoutTemplate 字段，本任务命名空间独立。
 *
 * 与任务 079 职责差异：
 * - 079：输入约束树，输出序列化查询（构造方向）
 * - 本任务：输入 DSL JSON，输出结构化摘要与风险（分析方向）
 * - 两者在 DOC 中声明为弱耦合，禁止跨包调用核心逻辑。
 */
public record EsDslApiRequest(
        @JsonProperty("dslId") String dslId,
        @JsonProperty("dsl") JsonNode dslNode,
        @JsonProperty("failOnScript") Boolean failOnScript,
        @JsonProperty("warnOnWildcard") Boolean warnOnWildcard
) {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 中文说明：failOnScript 默认值：false（仅警告不阻断）。
     * 与任务 079 failOnConflict 语义类似但职责不同：
     * - 079：冲突检测阻断
     * - 本任务：script 高危标记阻断
     * 禁止跨包复写参数默认值策略。
     */
    public boolean failOnScriptOrDefault() {
        return failOnScript != null && failOnScript;
    }

    public boolean warnOnWildcardOrDefault() {
        return warnOnWildcard == null || warnOnWildcard;
    }

    /**
     * 中文说明：将 DSL 转换为字符串形式。
     * 支持两种输入格式：JSON 对象或 JSON 字符串。
     */
    public String dsl() {
        if (dslNode == null) {
            return null;
        }
        if (dslNode.isTextual()) {
            return dslNode.asText();
        }
        try {
            return MAPPER.writeValueAsString(dslNode);
        } catch (JsonProcessingException ex) {
            return dslNode.toString();
        }
    }

    /**
     * 中文说明：从 String DSL 创建请求对象。
     * 方便测试代码直接使用字符串 DSL。
     */
    public static EsDslApiRequest fromStringDsl(
            String dslId, String dslText, Boolean failOnScript, Boolean warnOnWildcard) {
        try {
            return new EsDslApiRequest(dslId, MAPPER.readTree(dslText), failOnScript, warnOnWildcard);
        } catch (JsonProcessingException ex) {
            return new EsDslApiRequest(dslId, MAPPER.getNodeFactory().textNode(dslText), failOnScript, warnOnWildcard);
        }
    }
}
