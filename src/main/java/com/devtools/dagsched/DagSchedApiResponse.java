package com.devtools.dagsched;

import java.util.List;

/**
 * DAG 调度分析响应。
 * 禁止对空 DAG 静默返回非空时间表；空态码为空列表且 emptyDag=true。
 *
 * 与 Service 内部 AnalysisResult 一一对应，Controller 仅做转换。
 */
public record DagSchedApiResponse(
        String dagId,
        String depSyntaxVersion,
        String topoVersion,
        String scheduleVersion,
        boolean emptyDag,
        boolean hasCycle,
        int nodeCount,
        int edgeCount,
        int tierCount,
        List<TierNode> topoTiers,
        CriticalPath criticalPath,
        CycleWitness cycleWitness,
        List<IllegalRef> illegalRefs,
        boolean truncated,
        String tieBreakerKey,
        boolean success) {

    /**
     * 拓扑层节点：同一层可并行执行的节点。
     * 并列稳定排序键：节点名称字典序。
     */
    public record TierNode(
            int tierIndex,
            List<String> nodeNames) {
    }

    /**
     * 关键路径占位：最长路径的节点序列与估算时长。
     * 时长累加占位误差：来自调用方注入或默认值，不保证与真实执行一致。
     */
    public record CriticalPath(
            List<String> nodeNames,
            int totalDurationMinutes,
            boolean durationInjected) {
    }

    /**
     * 环 witness：检测到环时返回的路径证据。
     * 环路径表示：[A, B, C, A] 表示 A->B->C->A 环。
     */
    public record CycleWitness(
            List<String> cyclePath,
            String witnessSource) {
    }

    /**
     * 非法节点引用：边中引用了未声明的节点。
     */
    public record IllegalRef(
            String fromNode,
            String toNode,
            String missingNode,
            int lineNumber) {
    }
}
