package com.devtools.helmvalues;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Helm Values 合并 HTTP 请求体。
 * 字段命名空间与其他任务包无复写：
 * - 使用 mergeId/baseValues/overlayValues/arrayMergeStrategy 字段
 * - 本任务专注 Helm values YAML 深度合并与冲突检测
 *
 * 与 Helm 官方 merge 差异：
 * - 禁止静默类型 coerce，类型不匹配时产生 TYPE_CONFLICT witness
 * - 空 overlay 返回显式 EMPTY_OVERLAY 空态码，不静默返回 base
 * - 支持多种数组合并策略，不限于 Helm 默认的 REPLACE
 */
public record HelmValuesApiRequest(
        @JsonProperty("mergeId") String mergeId,
        @JsonProperty("baseValues") String baseValues,
        @JsonProperty("overlayValues") String overlayValues,
        @JsonProperty("arrayMergeStrategy") HelmValuesLimits.ArrayMergeStrategy arrayMergeStrategy,
        @JsonProperty("failOnTypeConflict") Boolean failOnTypeConflict,
        @JsonProperty("returnDiffOnly") Boolean returnDiffOnly
) {

    /**
     * 中文说明：arrayMergeStrategy 默认值：REPLACE（与 Helm 默认行为一致）。
     * 数组 merge 策略枚举见 HelmValuesLimits.ArrayMergeStrategy。
     */
    public HelmValuesLimits.ArrayMergeStrategy arrayMergeStrategyOrDefault() {
        return arrayMergeStrategy != null ? arrayMergeStrategy : HelmValuesLimits.ArrayMergeStrategy.REPLACE;
    }

    /**
     * 中文说明：failOnTypeConflict 默认值：true。
     * true 时类型冲突抛出异常阻断，false 时记录 witness 并继续合并。
     */
    public boolean failOnTypeConflictOrDefault() {
        return failOnTypeConflict == null || failOnTypeConflict;
    }

    /**
     * 中文说明：returnDiffOnly 默认值：false。
     * true 时仅返回 diff 摘要，false 时返回完整合并结果 + diff。
     */
    public boolean returnDiffOnlyOrDefault() {
        return returnDiffOnly != null && returnDiffOnly;
    }
}
