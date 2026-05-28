package com.devtools.topicpage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 专题页面编排解析器。
 * 职责：将 JSON 编排文本解析为组件树与依赖边集合；
 * 负责组件 id 去重、依赖边去重、超限校验。
 * 单源逻辑，禁止在 Controller 或适配层复制第二套解析语义。
 */
public final class TopicPageParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 中文说明：组件节点。
     * id：组件唯一标识；
     * type：组件类型；
     * parentId：父组件 id（null 表示顶层）；
     * childrenIds：子组件 id 列表（按渲染顺序）。
     */
    public record ComponentNode(
            String id,
            String type,
            String parentId,
            List<String> childrenIds) {
    }

    /**
     * 中文说明：依赖边。
     * from：依赖源组件 id；
     * to：依赖目标组件 id（from 依赖 to）。
     * 依赖边去重基于 (from, to) 元组。
     */
    public record DependencyEdge(String from, String to) {
    }

    /**
     * 中文说明：解析结果。
     * components：按 id 升序排列的组件列表；
     * edges：按 (from, to) 字典序排列的依赖边列表（已去重）；
     * rootComponentIds：顶层组件 id 列表（按出现顺序）。
     */
    public record ParseResult(
            List<ComponentNode> components,
            List<DependencyEdge> edges,
            List<String> rootComponentIds,
            String ruleVersion,
            String topicId) {
    }

    /**
     * 中文说明：解析编排 JSON 文本。
     * 依赖边去重：使用 LinkedHashSet 按 (from, to) 元组去重，保留首次出现顺序；
     * 组件 id 去重：检测重复 id 抛 INVALID_FORMAT；
     * 超限校验：组件数超 MAX_COMPONENTS_PER_TOPIC 或边数超 MAX_DEPENDENCY_EDGES 时抛 SIZE_REJECTED；
     * 最坏情况组件与边数上界：MAX_COMPONENTS_PER_TOPIC=500, MAX_DEPENDENCY_EDGES=2000。
     *
     * @param topicId    调用方注入的专题标识
     * @param layoutText JSON 编排文本
     * @return 解析结果（永不为 null）
     */
    public static ParseResult parse(String topicId, String layoutText) {
        if (layoutText == null || layoutText.isBlank()) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.INVALID_FORMAT,
                    "empty layout text",
                    "layoutText must not be null or blank");
        }

        JsonNode root;
        try {
            root = MAPPER.readTree(layoutText);
        } catch (JsonProcessingException e) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.INVALID_FORMAT,
                    "invalid JSON",
                    e.getMessage());
        }

        JsonNode ruleVersionNode = root.get("ruleVersion");
        String ruleVersion = ruleVersionNode != null ? ruleVersionNode.asText() : null;
        if (ruleVersion == null || !TopicPageLimits.ORCHESTRATION_RULE_VERSION.equals(ruleVersion)) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.RULE_VERSION_MISMATCH,
                    "rule version mismatch",
                    "expected=" + TopicPageLimits.ORCHESTRATION_RULE_VERSION + ", actual=" + ruleVersion);
        }

        JsonNode componentsNode = root.get("components");
        if (componentsNode == null || !componentsNode.isArray()) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.INVALID_FORMAT,
                    "missing or invalid components array",
                    "components must be a non-null array");
        }

        if (componentsNode.size() > TopicPageLimits.MAX_COMPONENTS_PER_TOPIC) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.SIZE_REJECTED,
                    "too many components",
                    "max=" + TopicPageLimits.MAX_COMPONENTS_PER_TOPIC + ", actual=" + componentsNode.size());
        }

        Map<String, ComponentNode> componentMap = new LinkedHashMap<>();
        Set<String> componentIds = new HashSet<>();
        List<String> rootIds = new ArrayList<>();

        for (JsonNode compNode : componentsNode) {
            JsonNode idNode = compNode.get("id");
            if (idNode == null || !idNode.isTextual()) {
                throw new TopicPageException(
                        TopicPageException.ErrorCode.INVALID_FORMAT,
                        "missing component id",
                        "component id must be non-null string");
            }
            String id = idNode.asText();
            if (id.isEmpty() || id.length() > TopicPageLimits.MAX_COMPONENT_ID_LENGTH) {
                throw new TopicPageException(
                        TopicPageException.ErrorCode.INVALID_FORMAT,
                        "invalid component id length",
                        "id=" + id + ", maxLength=" + TopicPageLimits.MAX_COMPONENT_ID_LENGTH);
            }
            if (!componentIds.add(id)) {
                throw new TopicPageException(
                        TopicPageException.ErrorCode.INVALID_FORMAT,
                        "duplicate component id",
                        "duplicate id=" + id);
            }

            JsonNode typeNode = compNode.get("type");
            if (typeNode == null || !typeNode.isTextual()) {
                throw new TopicPageException(
                        TopicPageException.ErrorCode.INVALID_FORMAT,
                        "missing component type",
                        "component id=" + id);
            }
            String type = typeNode.asText();

            JsonNode parentNode = compNode.get("parentId");
            String parentId = (parentNode != null && !parentNode.isNull()) ? parentNode.asText() : null;

            List<String> childrenIds = new ArrayList<>();
            JsonNode childrenNode = compNode.get("childrenIds");
            if (childrenNode != null && childrenNode.isArray()) {
                for (JsonNode child : childrenNode) {
                    childrenIds.add(child.asText());
                }
            }

            componentMap.put(id, new ComponentNode(id, type, parentId, Collections.unmodifiableList(childrenIds)));
            if (parentId == null) {
                rootIds.add(id);
            }
        }

        if (componentMap.isEmpty()) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.INVALID_FORMAT,
                    "empty components array",
                    "at least one component required");
        }

        JsonNode dependenciesNode = root.get("dependencies");
        Set<DependencyEdge> edgeSet = new LinkedHashSet<>();
        if (dependenciesNode != null && dependenciesNode.isArray()) {
            if (dependenciesNode.size() > TopicPageLimits.MAX_DEPENDENCY_EDGES) {
                throw new TopicPageException(
                        TopicPageException.ErrorCode.SIZE_REJECTED,
                        "too many dependency edges",
                        "max=" + TopicPageLimits.MAX_DEPENDENCY_EDGES + ", actual=" + dependenciesNode.size());
            }
            for (JsonNode depNode : dependenciesNode) {
                JsonNode fromNode = depNode.get("from");
                JsonNode toNode = depNode.get("to");
                if (fromNode == null || toNode == null || !fromNode.isTextual() || !toNode.isTextual()) {
                    throw new TopicPageException(
                            TopicPageException.ErrorCode.INVALID_FORMAT,
                            "invalid dependency edge",
                            "each edge requires 'from' and 'to' string fields");
                }
                String from = fromNode.asText();
                String to = toNode.asText();
                if (!componentMap.containsKey(from)) {
                    throw new TopicPageException(
                            TopicPageException.ErrorCode.INVALID_FORMAT,
                            "dependency edge references unknown component",
                            "from=" + from);
                }
                if (!componentMap.containsKey(to)) {
                    throw new TopicPageException(
                            TopicPageException.ErrorCode.INVALID_FORMAT,
                            "dependency edge references unknown component",
                            "to=" + to);
                }
                if (from.equals(to)) {
                    throw new TopicPageException(
                            TopicPageException.ErrorCode.INVALID_FORMAT,
                            "self-referential dependency edge",
                            "component=" + from);
                }
                edgeSet.add(new DependencyEdge(from, to));
            }
        }

        if (edgeSet.size() > TopicPageLimits.MAX_DEPENDENCY_EDGES) {
            throw new TopicPageException(
                    TopicPageException.ErrorCode.SIZE_REJECTED,
                    "too many distinct dependency edges after dedup",
                    "max=" + TopicPageLimits.MAX_DEPENDENCY_EDGES + ", actual=" + edgeSet.size());
        }

        List<ComponentNode> components = new ArrayList<>(componentMap.values());
        components.sort((a, b) -> a.id().compareTo(b.id()));

        List<DependencyEdge> edges = new ArrayList<>(edgeSet);
        edges.sort((a, b) -> {
            int cmp = a.from().compareTo(b.from());
            return cmp != 0 ? cmp : a.to().compareTo(b.to());
        });

        return new ParseResult(
                Collections.unmodifiableList(components),
                Collections.unmodifiableList(edges),
                Collections.unmodifiableList(rootIds),
                ruleVersion,
                topicId);
    }

    private TopicPageParser() {
    }
}
