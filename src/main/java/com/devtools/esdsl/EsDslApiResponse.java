package com.devtools.esdsl;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Elasticsearch Query DSL 摘要 HTTP 响应体。
 * 包含顶层结构摘要、bool 子句计数、风险 witness 与诊断信息。
 *
 * 字段命名空间与任务 079、183 无复写：
 * - 079 使用 query/nodeCount/outputBytes 字段
 * - 本任务使用 topLevelStructure/boolClauseCounts/riskWitnesses 字段
 * - 183 使用 renderedDocument/layoutWarnings 字段，命名空间独立
 */
public record EsDslApiResponse(
        @JsonProperty("dslId") String dslId,
        @JsonProperty("dslSubsetVersion") String dslSubsetVersion,
        @JsonProperty("summaryRulesVersion") String summaryRulesVersion,
        @JsonProperty("topLevelStructure") TopLevelStructure topLevelStructure,
        @JsonProperty("boolClauseCounts") BoolClauseCounts boolClauseCounts,
        @JsonProperty("aggSummary") AggSummary aggSummary,
        @JsonProperty("paginationInfo") PaginationInfo paginationInfo,
        @JsonProperty("riskWitnesses") List<RiskWitness> riskWitnesses,
        @JsonProperty("diagnostics") List<Diagnostic> diagnostics,
        @JsonProperty("totalNodes") int totalNodes,
        @JsonProperty("maxDepth") int maxDepth,
        @JsonProperty("dslBytes") int dslBytes,
        @JsonProperty("success") boolean success
) {
    /**
     * 中文说明：顶层结构分类，标识 query/filter/aggs 等顶层字段是否存在。
     * 与任务 079 约束树节点计数语义不同，本任务为存在性标记 + 节点数统计。
     */
    public record TopLevelStructure(
            @JsonProperty("hasQuery") boolean hasQuery,
            @JsonProperty("hasFilter") boolean hasFilter,
            @JsonProperty("hasAggs") boolean hasAggs,
            @JsonProperty("hasSort") boolean hasSort,
            @JsonProperty("hasSource") boolean hasSource,
            @JsonProperty("queryNodeCount") int queryNodeCount,
            @JsonProperty("filterNodeCount") int filterNodeCount
    ) {
    }

    /**
     * 中文说明：bool 子句各分支计数统计。
     * must/should/filter/must_not 四分支独立计数，便于慢查询预检。
     */
    public record BoolClauseCounts(
            @JsonProperty("mustCount") int mustCount,
            @JsonProperty("shouldCount") int shouldCount,
            @JsonProperty("filterCount") int filterCount,
            @JsonProperty("mustNotCount") int mustNotCount,
            @JsonProperty("totalBoolClauses") int totalBoolClauses,
            @JsonProperty("nestedBoolDepth") int nestedBoolDepth
    ) {
    }

    /**
     * 中文说明：聚合树摘要信息。
     * 包含聚合总数、最大嵌套深度、聚合类型分布（便于索引治理）。
     * 最坏情况节点数上界：MAX_AGGS_COUNT，解析阶段已拒绝超限。
     */
    public record AggSummary(
            @JsonProperty("totalAggs") int totalAggs,
            @JsonProperty("maxAggDepth") int maxAggDepth,
            @JsonProperty("aggTypes") List<String> aggTypes,
            @JsonProperty("hasNestedAggs") boolean hasNestedAggs
    ) {
    }

    /**
     * 中文说明：分页信息摘要。
     * 用于 deep pagination 风险检测：from+size 超阈值触发 WARNING。
     * search_after 使用时也给予提示（推荐但仍需注意性能）。
     */
    public record PaginationInfo(
            @JsonProperty("hasFrom") boolean hasFrom,
            @JsonProperty("hasSize") boolean hasSize,
            @JsonProperty("fromValue") Integer fromValue,
            @JsonProperty("sizeValue") Integer sizeValue,
            @JsonProperty("hasSearchAfter") boolean hasSearchAfter,
            @JsonProperty("isDeepPagination") boolean isDeepPagination
    ) {
    }

    /**
     * 中文说明：高风险查询 witness（见证点）。
     * 包含：script 字段检测、wildcard/regexp 查询、深度分页、超大 bool 子句等。
     * severity 分级：ERROR（阻断）/ WARNING（告警）/ INFO（提示）。
     */
    public record RiskWitness(
            @JsonProperty("type") String type,
            @JsonProperty("severity") String severity,
            @JsonProperty("path") String path,
            @JsonProperty("message") String message
    ) {
    }

    /**
     * 中文说明：诊断信息列表。
     * 包含：子集外构造提示、性能优化建议、解析过程中的非阻断性问题。
     * 与 riskWitnesses 的区别：diagnostics 偏提示，riskWitnesses 偏风险分级。
     */
    public record Diagnostic(
            @JsonProperty("code") String code,
            @JsonProperty("severity") String severity,
            @JsonProperty("message") String message
    ) {
    }
}
