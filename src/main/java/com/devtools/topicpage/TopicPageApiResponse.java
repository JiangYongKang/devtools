package com.devtools.topicpage;

import java.util.List;

/**
 * 专题页面编排响应体（单条）。
 * 字段覆盖编排合法标记、环 witness、缺失必选说明、草稿版本与不可保存原因。
 * warning 与 error 分离，严重级别通过 severity 字段区分，禁止混为同一输出而不带级别。
 */
public record TopicPageApiResponse(
        String topicId,
        String ruleVersion,
        String orchestrationDigest,
        int componentCount,
        int dependencyEdgeCount,
        boolean valid,
        String draftVersion,
        boolean draftSaved,
        String cannotSaveReason,
        List<CycleWitness> cycleWitnesses,
        List<MissingRequiredHint> missingRequired,
        List<LayoutConflictHint> layoutConflicts,
        List<UnknownComponentHint> unknownComponents,
        List<Diagnostic> diagnostics,
        boolean success) {

    /**
     * 中文说明：环 witness。
     * 描述一条环状依赖路径；path 为组件 id 列表（首尾相同表示环）。
     * severity：ERROR（阻断发布）或 WARNING（提示）。
     * 环 witness 截断：path 长度超过 32 时按访问顺序截断前 32 个节点并标记。
     */
    public record CycleWitness(
            String kind,
            String severity,
            List<String> path,
            boolean truncated,
            String message) {
    }

    /**
     * 中文说明：缺失必选组件提示。
     * 描述缺少的必选组件类型（如 PAGE_HEADER）。
     */
    public record MissingRequiredHint(
            String requiredType,
            String severity,
            String message) {
    }

    /**
     * 中文说明：布局冲突提示。
     * 描述组件布局约束冲突（如子组件数超限、父类型不匹配）。
     */
    public record LayoutConflictHint(
            String componentId,
            String componentType,
            String kind,
            String severity,
            String message) {
    }

    /**
     * 中文说明：未知组件类型提示。
     * 描述引用未在组件类型表中登记的组件类型。
     */
    public record UnknownComponentHint(
            String componentId,
            String unknownType,
            String severity,
            String message) {
    }

    /**
     * 中文说明：通用诊断条目。
     * code 用于与 DOC 错误体字段对齐；severity 取值 WARNING 或 ERROR。
     */
    public record Diagnostic(
            String code,
            String severity,
            String message) {
    }
}
