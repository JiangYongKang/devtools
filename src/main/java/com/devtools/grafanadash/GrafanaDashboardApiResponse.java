package com.devtools.grafanadash;

import java.util.List;

/**
 * Grafana Dashboard 校验响应。
 * 职责：输出变量列表、query 摘要、重复名 witness、schema 失败路径。
 *
 * warning 与 error 严格区分级别字段，禁止混为同一严重级别。
 *
 * 与 Prometheus 任务差异：
 * - 本任务专注 templating 变量审计，不包含执行计划
 * - 使用 variableList、querySummaryList 等字段
 * - 两者响应结构独立，禁止跨包复用。
 */
public record GrafanaDashboardApiResponse(
        String dashboardId,
        String dashboardSchemaVersion,
        String validationRulesVersion,
        List<VariableInfo> variableList,
        List<QuerySummary> querySummaryList,
        List<VariableConflictWitness> variableConflictWitnesses,
        List<SchemaFailurePath> schemaFailurePaths,
        List<Diagnostic> diagnostics,
        boolean truncated,
        boolean success
) {

    /**
     * 中文说明：templating 变量信息。
     * 包含变量名、类型、multi/includeAll 选项、变量分类标记。
     *
     * $__ 内置变量分类：BUILTIN，普通用户变量：USER，未识别：UNKNOWN。
     */
    public record VariableInfo(
            String variableName,
            String variableType,
            boolean multiEnabled,
            boolean includeAllEnabled,
            String variableCategory,
            String datasourcePlaceholder,
            String queryPlaceholder,
            String jsonPath
    ) {
    }

    /**
     * 中文说明：panel query 摘要。
     * 包含 panel 标识、datasource 占位检测、query 截断摘要、变量引用列表。
     *
     * query 截断：超过 MAX_QUERY_BYTES 时截断，truncated 字段标记。
     */
    public record QuerySummary(
            String panelId,
            String panelTitle,
            String panelType,
            String datasourceRef,
            boolean hasDatasourcePlaceholder,
            String queryTextTruncated,
            boolean queryTruncated,
            List<String> referencedVariables,
            boolean hasBuiltinVarSilent,
            String jsonPath
    ) {
    }

    /**
     * 中文说明：重复变量名冲突 witness。
     * 记录冲突变量名、冲突位置、参与冲突的所有变量路径。
     *
     * 冲突检测规则：变量名（忽略大小写？不，严格相等）完全相同即冲突。
     */
    public record VariableConflictWitness(
            String conflictVariableName,
            List<String> conflictVariablePaths,
            String message
    ) {
    }

    /**
     * 中文说明：schema 失败路径。
     * 记录不符合 schema 子集的 JSON 路径与原因。
     */
    public record SchemaFailurePath(
            String jsonPath,
            String failureReason,
            String actualValue
    ) {
    }

    /**
     * 中文说明：诊断信息。
     * 严格区分 severity：WARNING / ERROR，禁止混为同一级别。
     */
    public record Diagnostic(
            String code,
            String severity,
            String message,
            String jsonPath
    ) {
    }
}
