package com.devtools.grafanadash;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Grafana Dashboard 校验请求。
 * 职责：承载 dashboard JSON 与校验选项。
 *
 * 与其他任务的字段命名空间隔离：
 * - 使用 dashboardId、dashboardJson 字段
 * - 不与 Prometheus 任务的 promqlId、promqlText 复用
 * - 禁止跨包字段含义复用。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GrafanaDashboardApiRequest(
        String dashboardId,
        JsonNode dashboardJson,
        Boolean failOnVariableConflict,
        Boolean warnOnBuiltinVarSilent
) {

    /**
     * 中文说明：failOnVariableConflict 默认值。
     * 默认 true：检测到重复变量名冲突时整体阻断。
     */
    public boolean failOnVariableConflictOrDefault() {
        return failOnVariableConflict != null ? failOnVariableConflict : true;
    }

    /**
     * 中文说明：warnOnBuiltinVarSilent 默认值。
     * 默认 true：检测到 $__ 内置变量未被分类标记时触发 WARNING。
     */
    public boolean warnOnBuiltinVarSilentOrDefault() {
        return warnOnBuiltinVarSilent != null ? warnOnBuiltinVarSilent : true;
    }
}
