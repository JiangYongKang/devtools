package com.devtools.sqlexplain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

/**
 * SQL 执行计划分析核心服务。
 * 职责单源：计划解析、指标抽取、节点类型分布统计、Seq Scan 警告、
 * max cost/actual time 节点 witness、Top-N 慢节点排序、偏差检测、高亮摘要。
 * 禁止在 Controller 或适配层复制第二套节点 ID 相等语义或排序逻辑。
 *
 * 与任务 018 SQL 排版、181 WHERE 参数化的差异已在 DOC 与包注释中重申：
 * - 018 处理 SQL 源码格式化，不解析 EXPLAIN 输出。
 * - 181 处理 WHERE 谓词参数化，不涉及计划节点分析。
 * - 本服务命名空间 com.devtools.sqlexplain，不读取其他任务包内字段。
 *
 * 服务质量：相同计划文本与选项下指标列表与 Top-N 慢节点确定排序。
 * 批量分析：支持批量计划与部分失败索引，便于 runbook 与审计对齐。
 */
@Service
public class SqlExplainService {

    /**
     * 中文说明：单条执行计划分析入口。
     * 委托 SqlExplainParser 做流式解析，然后执行指标抽取与摘要。
     *
     * 各 dialect 行格式对齐：
     * - POSTGRES: cost 区间、rows、width、actual time（ANALYZE 时）
     * - MYSQL: 成本、扫描类型、表名
     *
     * indent 层级推断：通过前导空格或竖线计数确定层级，构建父子关系。
     *
     * 截断后指标缺失降级：
     * - isTruncated=true 标记截断
     * - 已解析节点的指标保留
     * - 缺失字段返回 null 而非默认值，避免误导
     *
     * 最坏情况节点数上界：SqlExplainLimits.MAX_NODES_PER_PLAN
     *
     * @param planId  计划标识
     * @param planText EXPLAIN 输出文本
     * @param dialect 方言提示
     * @param topN    Top-N 慢节点数
     * @param deviationThreshold actual 与 estimate 偏差阈值
     * @param includeNodeDetails 是否返回完整节点详情
     * @return 分析结果（永不为 null）
     */
    public AnalysisResult analyze(
            String planId,
            String planText,
            String dialect,
            int topN,
            double deviationThreshold,
            boolean includeNodeDetails) {

        SqlExplainParser.ParseResult parseResult = SqlExplainParser.parse(planId, planText, dialect);
        return analyzeParsed(parseResult, topN, deviationThreshold, includeNodeDetails);
    }

    /**
     * 中文说明：基于已解析的 ParseResult 执行分析。
     * 用于单测直接构造 ParseResult 时复用。
     */
    public AnalysisResult analyzeParsed(
            SqlExplainParser.ParseResult parseResult,
            int topN,
            double deviationThreshold,
            boolean includeNodeDetails) {

        if (parseResult == null) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.INVALID_FORMAT,
                    "null parse result",
                    "parseResult must not be null");
        }

        List<PlanNode> nodes = parseResult.nodes();

        Map<String, Integer> nodeTypeDistribution = computeNodeTypeDistribution(nodes);

        List<SqlExplainApiResponse.SeqScanWarning> seqScanWarnings = collectSeqScanWarnings(nodes);

        SqlExplainApiResponse.CostWitness maxCostWitness = findMaxCostWitness(nodes);

        SqlExplainApiResponse.TimeWitness maxTimeWitness = findMaxTimeWitness(nodes);

        List<SqlExplainApiResponse.SlowNode> topSlowNodes = computeTopSlowNodes(
                nodes, topN, parseResult.isAnalyzed());

        List<SqlExplainApiResponse.DeviationWarning> deviationWarnings =
                collectDeviationWarnings(nodes, deviationThreshold);

        List<String> highlights = generateHighlights(nodes, parseResult.isTruncated());

        List<SqlExplainApiResponse.PlanNodeDetail> nodeDetails = includeNodeDetails
                ? nodes.stream().map(this::toDetail).collect(Collectors.toList())
                : null;

        return new AnalysisResult(
                parseResult.planId(),
                SqlExplainLimits.DIALECT_TABLE_VERSION,
                parseResult.detectedDialect(),
                parseResult.isAnalyzed() ? "TEXT_ANALYZED" : "TEXT",
                parseResult.totalNodes(),
                parseResult.maxDepth(),
                parseResult.isTruncated(),
                parseResult.isAnalyzed(),
                Collections.unmodifiableMap(nodeTypeDistribution),
                Collections.unmodifiableList(seqScanWarnings),
                maxCostWitness,
                maxTimeWitness,
                Collections.unmodifiableList(topSlowNodes),
                Collections.unmodifiableList(deviationWarnings),
                Collections.unmodifiableList(highlights),
                nodeDetails,
                !parseResult.isTruncated());
    }

    /**
     * 中文说明：批量分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     */
    public BatchResult analyzeBatch(List<SqlExplainApiRequest> items) {
        if (items == null) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.INVALID_FORMAT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > SqlExplainLimits.MAX_BATCH_ITEMS) {
            throw new SqlExplainException(
                    SqlExplainException.ErrorCode.BATCH_TOO_LARGE,
                    "batch too large",
                    "max=" + SqlExplainLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<SqlExplainBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            SqlExplainApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new SqlExplainBatchApiResponse.BatchFailure(
                        i,
                        SqlExplainException.ErrorCode.INVALID_FORMAT.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(analyze(
                        r.planId(),
                        r.planText(),
                        r.dialectOrDefault(),
                        r.topNOrDefault(),
                        r.deviationThresholdOrDefault(),
                        r.includeNodeDetailsOrDefault()));
            } catch (SqlExplainException ex) {
                results.add(null);
                failures.add(new SqlExplainBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：计算节点类型分布。
     * 相同计划文本与选项下结果确定。
     */
    private Map<String, Integer> computeNodeTypeDistribution(List<PlanNode> nodes) {
        Map<String, Integer> dist = new LinkedHashMap<>();
        for (PlanNode n : nodes) {
            String type = n.nodeType() == null ? "UNKNOWN" : n.nodeType();
            dist.merge(type, 1, Integer::sum);
        }
        return dist;
    }

    /**
     * 中文说明：收集全表扫描警告。
     * 标记所有 Seq Scan 节点，便于 DBA 快速定位性能隐患。
     */
    private List<SqlExplainApiResponse.SeqScanWarning> collectSeqScanWarnings(List<PlanNode> nodes) {
        List<SqlExplainApiResponse.SeqScanWarning> warnings = new ArrayList<>();
        for (PlanNode n : nodes) {
            if (n.isSeqScan()) {
                warnings.add(new SqlExplainApiResponse.SeqScanWarning(
                        n.nodeId(),
                        n.nodeType(),
                        n.tableName(),
                        n.costTotal(),
                        n.estimatedRows(),
                        n.actualTimeTotal()));
            }
        }
        return warnings;
    }

    /**
     * 中文说明：查找最大 cost 节点见证。
     * 按 costTotal 降序，相同则按 nodeId 升序确保确定排序。
     */
    private SqlExplainApiResponse.CostWitness findMaxCostWitness(List<PlanNode> nodes) {
        return nodes.stream()
                .filter(n -> n.costTotal() != null)
                .max(Comparator.comparingDouble((PlanNode n) -> n.costTotal())
                        .thenComparingInt(PlanNode::nodeId))
                .map(n -> new SqlExplainApiResponse.CostWitness(
                        n.nodeId(),
                        n.nodeType(),
                        n.tableName(),
                        n.costStart(),
                        n.costTotal(),
                        n.estimatedRows()))
                .orElse(null);
    }

    /**
     * 中文说明：查找最大 actual time 节点见证。
     * 仅 EXPLAIN ANALYZE 时有值。按 actualTimeTotal 降序。
     */
    private SqlExplainApiResponse.TimeWitness findMaxTimeWitness(List<PlanNode> nodes) {
        return nodes.stream()
                .filter(n -> n.actualTimeTotal() != null)
                .max(Comparator.comparingDouble((PlanNode n) -> n.actualTimeTotal())
                        .thenComparingInt(PlanNode::nodeId))
                .map(n -> new SqlExplainApiResponse.TimeWitness(
                        n.nodeId(),
                        n.nodeType(),
                        n.tableName(),
                        n.actualTimeFirst(),
                        n.actualTimeTotal(),
                        n.actualRows(),
                        n.loops()))
                .orElse(null);
    }

    /**
     * 中文说明：计算 Top-N 慢节点。
     * 排序策略：
     * - 有 actualTimeTotal 时，按 actualTimeTotal 降序
     * - 无 actualTimeTotal 时，按 costTotal 降序
     * - 相同则按 nodeId 升序确保确定排序
     *
     * 相同计划文本与选项下排序确定。
     */
    private List<SqlExplainApiResponse.SlowNode> computeTopSlowNodes(
            List<PlanNode> nodes, int topN, boolean hasActualTime) {

        int limit = Math.min(topN, nodes.size());
        List<PlanNode> sorted;

        if (hasActualTime) {
            sorted = nodes.stream()
                    .sorted(Comparator.comparingDouble((PlanNode n) ->
                                    n.actualTimeTotal() != null ? -n.actualTimeTotal() : Double.MAX_VALUE)
                            .thenComparingDouble(n -> n.costTotal() != null ? -n.costTotal() : Double.MAX_VALUE)
                            .thenComparingInt(PlanNode::nodeId))
                    .limit(limit)
                    .collect(Collectors.toList());
        } else {
            sorted = nodes.stream()
                    .sorted(Comparator.comparingDouble((PlanNode n) ->
                                    n.costTotal() != null ? -n.costTotal() : Double.MAX_VALUE)
                            .thenComparingInt(PlanNode::nodeId))
                    .limit(limit)
                    .collect(Collectors.toList());
        }

        List<SqlExplainApiResponse.SlowNode> result = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            PlanNode n = sorted.get(i);
            result.add(new SqlExplainApiResponse.SlowNode(
                    n.nodeId(),
                    n.nodeType(),
                    n.tableName(),
                    n.costTotal(),
                    n.actualTimeTotal(),
                    n.estimatedRows(),
                    n.actualRows(),
                    n.rowsDeviationRatio(),
                    i + 1));
        }
        return result;
    }

    /**
     * 中文说明：收集行数估计偏差警告。
     * actual / estimate 超过阈值时触发。
     * 仅 EXPLAIN ANALYZE 时有值。
     */
    private List<SqlExplainApiResponse.DeviationWarning> collectDeviationWarnings(
            List<PlanNode> nodes, double threshold) {

        List<SqlExplainApiResponse.DeviationWarning> warnings = new ArrayList<>();
        for (PlanNode n : nodes) {
            Double ratio = n.rowsDeviationRatio();
            if (ratio != null && ratio > threshold) {
                warnings.add(new SqlExplainApiResponse.DeviationWarning(
                        n.nodeId(),
                        n.nodeType(),
                        n.tableName(),
                        n.estimatedRows(),
                        n.actualRows(),
                        ratio));
            }
        }
        return warnings;
    }

    /**
     * 中文说明：生成高亮摘要。
     * 为 runbook 与审计提供快速摘要信息：
     * - 节点总数
     * - 最大深度
     * - 是否截断
     * - 是否有 Seq Scan
     * - max cost / max time 摘要
     */
    private List<String> generateHighlights(List<PlanNode> nodes, boolean isTruncated) {
        List<String> highlights = new ArrayList<>();

        highlights.add(String.format("Total nodes: %d", nodes.size()));

        int maxDepth = nodes.stream().mapToInt(PlanNode::indentLevel).max().orElse(0) + 1;
        highlights.add(String.format("Max depth: %d", maxDepth));

        if (isTruncated) {
            highlights.add("WARNING: Plan is truncated - analysis may be incomplete");
        }

        long seqScanCount = nodes.stream().filter(PlanNode::isSeqScan).count();
        if (seqScanCount > 0) {
            highlights.add(String.format("WARNING: %d Seq Scan(s) detected - consider adding indexes", seqScanCount));
        }

        double maxCost = nodes.stream()
                .filter(n -> n.costTotal() != null)
                .mapToDouble(PlanNode::costTotal)
                .max()
                .orElse(0);
        highlights.add(String.format("Max cost: %.2f", maxCost));

        boolean hasAnalyzed = nodes.stream().anyMatch(n -> n.actualTimeTotal() != null);
        if (hasAnalyzed) {
            double maxTime = nodes.stream()
                    .filter(n -> n.actualTimeTotal() != null)
                    .mapToDouble(PlanNode::actualTimeTotal)
                    .max()
                    .orElse(0);
            highlights.add(String.format("Max actual time: %.3f ms", maxTime));
        }

        return highlights;
    }

    private SqlExplainApiResponse.PlanNodeDetail toDetail(PlanNode n) {
        return new SqlExplainApiResponse.PlanNodeDetail(
                n.nodeId(),
                n.indentLevel(),
                n.nodeType(),
                n.tableName(),
                n.indexName(),
                n.costStart(),
                n.costTotal(),
                n.estimatedRows(),
                n.estimatedWidth(),
                n.actualTimeFirst(),
                n.actualTimeTotal(),
                n.actualRows(),
                n.loops(),
                n.isSeqScan(),
                n.isIndexScan());
    }

    /**
     * 中文说明：单条计划分析结果。
     * 与 SqlExplainApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record AnalysisResult(
            String planId,
            String dialectTableVersion,
            String detectedDialect,
            String detectedFormat,
            int totalNodes,
            int maxDepth,
            boolean isTruncated,
            boolean isAnalyzed,
            Map<String, Integer> nodeTypeDistribution,
            List<SqlExplainApiResponse.SeqScanWarning> seqScanWarnings,
            SqlExplainApiResponse.CostWitness maxCostWitness,
            SqlExplainApiResponse.TimeWitness maxTimeWitness,
            List<SqlExplainApiResponse.SlowNode> topSlowNodes,
            List<SqlExplainApiResponse.DeviationWarning> deviationWarnings,
            List<String> highlights,
            List<SqlExplainApiResponse.PlanNodeDetail> nodeDetails,
            boolean success) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 SqlExplainBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<SqlExplainBatchApiResponse.BatchFailure> partialFailures) {
    }
}
