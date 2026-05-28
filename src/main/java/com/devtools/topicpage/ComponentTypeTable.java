package com.devtools.topicpage;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 组件类型子集与布局约束表。
 * 所有登记项由 DOC 锁定，运行时不可变。
 * 与其他任务字段无复写关系，命名空间独立。
 */
public final class ComponentTypeTable {

    /**
     * 中文说明：组件布局约束。
     * maxChildren：最大子组件数（容器类有效，-1 表示非容器）。
     * allowedParents：允许的父组件类型集合（空表示顶层）。
     * required：是否为专题必选组件类型（每个专题至少一个）。
     */
    public record ComponentTypeMeta(
            String type,
            int maxChildren,
            Set<String> allowedParents,
            boolean required,
            String description) {
    }

    private static final Map<String, ComponentTypeMeta> TABLE;

    static {
        Map<String, ComponentTypeMeta> m = new LinkedHashMap<>();

        m.put("PAGE_HEADER", new ComponentTypeMeta(
                "PAGE_HEADER", 0, Set.of(), true,
                "页面头部，专题页必须存在，非容器"));

        m.put("PAGE_FOOTER", new ComponentTypeMeta(
                "PAGE_FOOTER", 0, Set.of(), false,
                "页面底部，非容器"));

        m.put("BANNER_CAROUSEL", new ComponentTypeMeta(
                "BANNER_CAROUSEL", 0, Set.of("SECTION_CONTAINER"), false,
                "轮播横幅，非容器，必须位于 SECTION_CONTAINER 内"));

        m.put("SECTION_CONTAINER", new ComponentTypeMeta(
                "SECTION_CONTAINER", 20, Set.of(), false,
                "区块容器，最多 20 个子组件，可位于顶层"));

        m.put("GRID_LAYOUT", new ComponentTypeMeta(
                "GRID_LAYOUT", 12, Set.of("SECTION_CONTAINER"), false,
                "栅格布局，最多 12 个子组件（12 栅格），必须位于 SECTION_CONTAINER 内"));

        m.put("PRODUCT_CARD", new ComponentTypeMeta(
                "PRODUCT_CARD", 0, Set.of("GRID_LAYOUT", "SECTION_CONTAINER"), false,
                "商品卡片，非容器，可位于栅格或区块内"));

        m.put("TEXT_BLOCK", new ComponentTypeMeta(
                "TEXT_BLOCK", 0, Set.of("SECTION_CONTAINER", "GRID_LAYOUT"), false,
                "文本块，非容器"));

        m.put("IMAGE_BLOCK", new ComponentTypeMeta(
                "IMAGE_BLOCK", 0, Set.of("SECTION_CONTAINER", "GRID_LAYOUT"), false,
                "图片块，非容器"));

        m.put("BUTTON_GROUP", new ComponentTypeMeta(
                "BUTTON_GROUP", 5, Set.of("SECTION_CONTAINER", "GRID_LAYOUT"), false,
                "按钮组，最多 5 个子按钮"));

        m.put("BUTTON", new ComponentTypeMeta(
                "BUTTON", 0, Set.of("BUTTON_GROUP"), false,
                "按钮，非容器，必须位于 BUTTON_GROUP 内"));

        m.put("COUNT_DOWN", new ComponentTypeMeta(
                "COUNT_DOWN", 0, Set.of("SECTION_CONTAINER", "GRID_LAYOUT"), false,
                "倒计时组件，非容器"));

        m.put("FLOATING_LAYER", new ComponentTypeMeta(
                "FLOATING_LAYER", 3, Set.of(), false,
                "悬浮层，最多 3 个子组件，顶层"));

        TABLE = Collections.unmodifiableMap(m);
    }

    /**
     * 中文说明：查询组件类型元数据。
     * 返回 null 表示类型未知，触发 UNKNOWN_COMPONENT_TYPE。
     */
    public static ComponentTypeMeta typeOf(String componentType) {
        if (componentType == null) {
            return null;
        }
        return TABLE.get(componentType);
    }

    /**
     * 中文说明：返回所有已知组件类型列表（按插入顺序）。
     * 用于 DOC 生成与 API 文档对齐。
     */
    public static List<String> allTypes() {
        return List.copyOf(TABLE.keySet());
    }

    /**
     * 中文说明：返回所有必选组件类型集合。
     * 用于缺失必选检测。
     */
    public static Set<String> requiredTypes() {
        return TABLE.entrySet().stream()
                .filter(e -> e.getValue().required())
                .map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    private ComponentTypeTable() {
    }
}
