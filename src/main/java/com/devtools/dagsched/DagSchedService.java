package com.devtools.dagsched;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import org.springframework.stereotype.Service;

/**
 * DAG 调度治理核心服务。
 * 依赖解析、拓扑分层、时间表占位、环检测单源实现，禁止在 Controller 复制第二套。
 *
 * 本任务仅基于文本依赖生成时间表占位，不提交或触发真实作业。
 * 时间表启发式：关键路径时长为节点时长累加，不考虑资源竞争、执行重试等真实调度因素。
 *
 * 并发批量解析：仅对输入依赖文本构造只读快照，结果按输入顺序稳定返回。
 * 禁止对环静默输出合法全序；环检测必须返回明确 witness 或抛出异常。
 */
@Service
public class DagSchedService {

    /**
     * 中文说明：单 DAG 调度分析入口。
     * 处理流程：解析 → 环检测 → 拓扑分层 → 关键路径估算。
     *
     * 边去重：Parser 阶段已通过 LinkedHashSet 去重，此处不再重复处理。
     * 并列稳定排序键：节点名称字典序，确保相同输入分层顺序确定。
     * 时长累加占位误差：时长来自调用方注入或默认值，不保证与真实执行一致。
     *
     * 最坏情况节点与边数上界：MAX_NODES=5000, MAX_EDGES=20000，解析阶段已拒绝超限。
     *
     * @param dagId DAG 标识
     * @param depText 依赖文本
     * @param nodeDurationsMinutes 节点时长映射（可选，为 null 时使用默认值）
     * @param failOnCycle 遇环是否抛出异常
     * @return 分析结果
     */
    public AnalysisResult analyze(
            String dagId,
            String depText,
            Map<String, Integer> nodeDurationsMinutes,
            boolean failOnCycle) {

        DagSchedParser.ParsedDag parsed = DagSchedParser.parse(dagId, depText);

        if (parsed.isEmpty()) {
            return emptyResult(dagId, parsed.truncated());
        }

        Map<String, List<String>> adj = buildAdjacencyList(parsed);
        Map<String, Integer> inDegree = buildInDegreeMap(parsed);

        List<String> cycleWitness = detectCycle(parsed.nodes(), adj);
        if (cycleWitness != null && !cycleWitness.isEmpty()) {
            if (failOnCycle) {
                throw new DagSchedException(
                        DagSchedException.ErrorCode.CYCLE_DETECTED,
                        "检测到依赖环",
                        "cyclePath=" + String.join(" -> ", cycleWitness));
            }
            return cycleResult(dagId, parsed, cycleWitness);
        }

        List<List<String>> tiers = topologicalSort(parsed.nodes(), adj, inDegree);
        CriticalPathResult cpResult = computeCriticalPath(
                parsed.nodes(), adj, inDegree, tiers, nodeDurationsMinutes);

        return buildSuccessResult(dagId, parsed, tiers, cpResult);
    }

    /**
     * 中文说明：批量 DAG 分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     */
    public BatchResult analyzeBatch(List<DagSchedApiRequest> items) {
        if (items == null) {
            throw new DagSchedException(
                    DagSchedException.ErrorCode.NULL_INPUT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > DagSchedLimits.MAX_BATCH_ITEMS) {
            throw new DagSchedException(
                    DagSchedException.ErrorCode.SIZE_REJECTED,
                    "批量条数超限",
                    "max=" + DagSchedLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<DagSchedBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            DagSchedApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new DagSchedBatchApiResponse.BatchFailure(
                        i,
                        DagSchedException.ErrorCode.NULL_INPUT.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(analyze(
                        r.dagId(),
                        r.depText(),
                        r.nodeDurationsMinutes(),
                        r.failOnCycle()));
            } catch (DagSchedException ex) {
                results.add(null);
                failures.add(new DagSchedBatchApiResponse.BatchFailure(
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
     * 中文说明：构建邻接表。
     * 节点相等语义：字符串相等，与 Parser 保持一致。
     */
    private Map<String, List<String>> buildAdjacencyList(DagSchedParser.ParsedDag parsed) {
        Map<String, List<String>> adj = new HashMap<>();
        for (String node : parsed.nodes()) {
            adj.put(node, new ArrayList<>());
        }
        for (DagSchedParser.Edge edge : parsed.edges()) {
            adj.get(edge.from()).add(edge.to());
        }
        for (List<String> neighbors : adj.values()) {
            Collections.sort(neighbors);
        }
        return adj;
    }

    /**
     * 中文说明：构建入度映射。
     * 用于 Kahn 算法拓扑排序。
     */
    private Map<String, Integer> buildInDegreeMap(DagSchedParser.ParsedDag parsed) {
        Map<String, Integer> inDegree = new HashMap<>();
        for (String node : parsed.nodes()) {
            inDegree.put(node, 0);
        }
        for (DagSchedParser.Edge edge : parsed.edges()) {
            inDegree.put(edge.to(), inDegree.get(edge.to()) + 1);
        }
        return inDegree;
    }

    /**
     * 中文说明：环检测（DFS 三色算法）。
     * 返回环 witness 路径（如 [A, B, C, A] 表示 A->B->C->A 环），无环返回 null。
     * 禁止对环静默输出合法全序；检测到环必须明确返回 witness。
     */
    private List<String> detectCycle(Set<String> nodes, Map<String, List<String>> adj) {
        Map<String, String> color = new HashMap<>();
        Map<String, String> parent = new HashMap<>();
        List<String> cyclePath = new ArrayList<>();

        for (String node : nodes) {
            color.put(node, "WHITE");
        }

        List<String> sortedNodes = new ArrayList<>(nodes);
        Collections.sort(sortedNodes);

        for (String node : sortedNodes) {
            if ("WHITE".equals(color.get(node))) {
                if (dfsCycle(node, adj, color, parent, cyclePath)) {
                    Collections.reverse(cyclePath);
                    return cyclePath;
                }
            }
        }

        return null;
    }

    private boolean dfsCycle(
            String u,
            Map<String, List<String>> adj,
            Map<String, String> color,
            Map<String, String> parent,
            List<String> cyclePath) {

        color.put(u, "GRAY");

        for (String v : adj.get(u)) {
            if ("GRAY".equals(color.get(v))) {
                cyclePath.add(v);
                String cur = u;
                while (!cur.equals(v)) {
                    cyclePath.add(cur);
                    cur = parent.get(cur);
                }
                cyclePath.add(v);
                return true;
            }
            if ("WHITE".equals(color.get(v))) {
                parent.put(v, u);
                if (dfsCycle(v, adj, color, parent, cyclePath)) {
                    return true;
                }
            }
        }

        color.put(u, "BLACK");
        return false;
    }

    /**
     * 中文说明：Kahn 算法拓扑分层。
     * 并列稳定排序键：同层节点按字典序排列，确保相同输入结果确定。
     * 返回分层列表，每层为可并行执行的节点集合。
     */
    private List<List<String>> topologicalSort(
            Set<String> nodes,
            Map<String, List<String>> adj,
            Map<String, Integer> inDegree) {

        Map<String, Integer> inDegreeCopy = new HashMap<>(inDegree);
        Queue<String> queue = new LinkedList<>();

        List<String> sortedNodes = new ArrayList<>(nodes);
        Collections.sort(sortedNodes);

        for (String node : sortedNodes) {
            if (inDegreeCopy.get(node) == 0) {
                queue.offer(node);
            }
        }

        List<List<String>> tiers = new ArrayList<>();

        while (!queue.isEmpty()) {
            int levelSize = queue.size();
            List<String> tier = new ArrayList<>();

            for (int i = 0; i < levelSize; i++) {
                String u = queue.poll();
                tier.add(u);
            }

            Collections.sort(tier);
            tiers.add(tier);

            for (String u : tier) {
                for (String v : adj.get(u)) {
                    inDegreeCopy.put(v, inDegreeCopy.get(v) - 1);
                    if (inDegreeCopy.get(v) == 0) {
                        queue.offer(v);
                    }
                }
            }
        }

        return tiers;
    }

    /**
     * 中文说明：关键路径估算（最长路径）。
     * 时长累加占位误差：使用调用方注入时长或默认值，不保证与真实执行一致。
     * 时间表启发式：假设无资源限制，所有可并行节点同时执行。
     */
    private CriticalPathResult computeCriticalPath(
            Set<String> nodes,
            Map<String, List<String>> adj,
            Map<String, Integer> inDegree,
            List<List<String>> tiers,
            Map<String, Integer> nodeDurationsMinutes) {

        boolean durationInjected = nodeDurationsMinutes != null && !nodeDurationsMinutes.isEmpty();
        Map<String, Integer> duration = new HashMap<>();
        for (String node : nodes) {
            if (durationInjected && nodeDurationsMinutes.containsKey(node)) {
                duration.put(node, Math.max(0, nodeDurationsMinutes.get(node)));
            } else {
                duration.put(node, DagSchedLimits.DEFAULT_DURATION_MINUTES);
            }
        }

        Map<String, Integer> earliestFinish = new HashMap<>();
        Map<String, String> predecessor = new HashMap<>();
        String endNode = null;
        int maxFinish = 0;

        for (List<String> tier : tiers) {
            for (String node : tier) {
                int nodeDuration = duration.get(node);
                int maxPredFinish = 0;

                for (Map.Entry<String, Integer> entry : inDegree.entrySet()) {
                    String potentialPred = entry.getKey();
                    if (adj.get(potentialPred).contains(node)) {
                        int predFinish = earliestFinish.getOrDefault(potentialPred, 0);
                        if (predFinish > maxPredFinish) {
                            maxPredFinish = predFinish;
                            predecessor.put(node, potentialPred);
                        }
                    }
                }

                int finish = maxPredFinish + nodeDuration;
                earliestFinish.put(node, finish);

                if (finish > maxFinish) {
                    maxFinish = finish;
                    endNode = node;
                }
            }
        }

        List<String> path = new ArrayList<>();
        String cur = endNode;
        while (cur != null) {
            path.add(cur);
            cur = predecessor.get(cur);
        }
        Collections.reverse(path);

        return new CriticalPathResult(
                Collections.unmodifiableList(path),
                maxFinish,
                durationInjected);
    }

    /**
     * 中文说明：空 DAG 结果。
     * 禁止对空 DAG 静默返回非空时间表；emptyDag=true 且 topoTiers 为空。
     */
    private AnalysisResult emptyResult(String dagId, boolean truncated) {
        return new AnalysisResult(
                dagId,
                DagSchedLimits.DEP_SYNTAX_VERSION,
                DagSchedLimits.TOPO_VERSION,
                DagSchedLimits.SCHEDULE_VERSION,
                true,
                false,
                0,
                0,
                0,
                Collections.emptyList(),
                null,
                null,
                Collections.emptyList(),
                truncated,
                DagSchedLimits.TIE_BREAKER_KEY,
                true);
    }

    /**
     * 中文说明：环检测结果。
     * hasCycle=true，附 cycleWitness 路径。
     */
    private AnalysisResult cycleResult(
            String dagId,
            DagSchedParser.ParsedDag parsed,
            List<String> cycleWitness) {

        return new AnalysisResult(
                dagId,
                DagSchedLimits.DEP_SYNTAX_VERSION,
                DagSchedLimits.TOPO_VERSION,
                DagSchedLimits.SCHEDULE_VERSION,
                false,
                true,
                parsed.nodes().size(),
                parsed.edges().size(),
                0,
                Collections.emptyList(),
                null,
                new DagSchedApiResponse.CycleWitness(
                        Collections.unmodifiableList(cycleWitness),
                        "DFS_COLORING"),
                Collections.unmodifiableList(parsed.illegalRefs()),
                parsed.truncated(),
                DagSchedLimits.TIE_BREAKER_KEY,
                false);
    }

    /**
     * 中文说明：成功分析结果。
     * 含拓扑分层、关键路径、无环。
     */
    private AnalysisResult buildSuccessResult(
            String dagId,
            DagSchedParser.ParsedDag parsed,
            List<List<String>> tiers,
            CriticalPathResult cpResult) {

        List<DagSchedApiResponse.TierNode> topoTiers = new ArrayList<>();
        for (int i = 0; i < tiers.size(); i++) {
            topoTiers.add(new DagSchedApiResponse.TierNode(i, tiers.get(i)));
        }

        return new AnalysisResult(
                dagId,
                DagSchedLimits.DEP_SYNTAX_VERSION,
                DagSchedLimits.TOPO_VERSION,
                DagSchedLimits.SCHEDULE_VERSION,
                false,
                false,
                parsed.nodes().size(),
                parsed.edges().size(),
                tiers.size(),
                Collections.unmodifiableList(topoTiers),
                new DagSchedApiResponse.CriticalPath(
                        cpResult.path(),
                        cpResult.totalDurationMinutes(),
                        cpResult.durationInjected()),
                null,
                Collections.unmodifiableList(parsed.illegalRefs()),
                parsed.truncated(),
                DagSchedLimits.TIE_BREAKER_KEY,
                parsed.illegalRefs().isEmpty());
    }

    /**
     * 中文说明：关键路径计算中间结果。
     */
    private record CriticalPathResult(
            List<String> path,
            int totalDurationMinutes,
            boolean durationInjected) {
    }

    /**
     * 中文说明：单 DAG 分析结果。
     * 与 DagSchedApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record AnalysisResult(
            String dagId,
            String depSyntaxVersion,
            String topoVersion,
            String scheduleVersion,
            boolean emptyDag,
            boolean hasCycle,
            int nodeCount,
            int edgeCount,
            int tierCount,
            List<DagSchedApiResponse.TierNode> topoTiers,
            DagSchedApiResponse.CriticalPath criticalPath,
            DagSchedApiResponse.CycleWitness cycleWitness,
            List<DagSchedApiResponse.IllegalRef> illegalRefs,
            boolean truncated,
            String tieBreakerKey,
            boolean success) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 DagSchedBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<DagSchedBatchApiResponse.BatchFailure> partialFailures) {
    }
}
