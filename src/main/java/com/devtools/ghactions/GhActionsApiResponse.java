package com.devtools.ghactions;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * GitHub Actions Workflow 摘要 HTTP 响应体。
 * 包含 job 邻接表、分层拓扑序、matrix 占位信息、needs 环 witness 与 unknown job 引用。
 *
 * 静态图 disclaimer：本工具执行静态 needs 分析而非运行队列真值，
 * 不连接 GitHub API，环检测基于 YAML 文本解析结果。
 *
 * 最坏情况 job 数上界：MAX_JOBS，解析阶段已拒绝超限。
 * reusable workflow 引用占位：检测到 uses: 时标记为 REUSABLE_CALL，不递归解析被调用 workflow。
 * matrix 展开启发式：维度乘积 <= MAX_MATRIX_EXPANSION 时列举全部，否则使用占位符。
 * secrets 掩码：启用时将 ${{ secrets.* }} 替换为 [SECURE]，禁止明文回显。
 */
public record GhActionsApiResponse(
        @JsonProperty("workflowId") String workflowId,
        @JsonProperty("actionsSubsetVersion") String actionsSubsetVersion,
        @JsonProperty("summaryRulesVersion") String summaryRulesVersion,
        @JsonProperty("staticAnalysisDisclaimer") String staticAnalysisDisclaimer,
        @JsonProperty("totalJobs") int totalJobs,
        @JsonProperty("hasCycle") boolean hasCycle,
        @JsonProperty("hasUnknownJobRef") boolean hasUnknownJobRef,
        @JsonProperty("hasReusableWorkflow") boolean hasReusableWorkflow,
        @JsonProperty("hasMatrix") boolean hasMatrix,
        @JsonProperty("jobAdjacency") Map<String, List<String>> jobAdjacency,
        @JsonProperty("topologicalLevels") List<List<String>> topologicalLevels,
        @JsonProperty("jobDetails") Map<String, JobDetail> jobDetails,
        @JsonProperty("cycleWitnesses") List<CycleWitness> cycleWitnesses,
        @JsonProperty("unknownJobRefs") List<UnknownJobRef> unknownJobRefs,
        @JsonProperty("reusableCalls") List<ReusableCall> reusableCalls,
        @JsonProperty("secretsMasked") boolean secretsMasked,
        @JsonProperty("workflowBytes") int workflowBytes,
        @JsonProperty("success") boolean success
) {
    /**
     * 中文说明：job 详情。
     * 包含 needs 列表、matrix 维度信息、是否为 reusable call、job 类型标记。
     */
    public record JobDetail(
            @JsonProperty("jobId") String jobId,
            @JsonProperty("needs") List<String> needs,
            @JsonProperty("jobType") String jobType,
            @JsonProperty("hasMatrix") boolean hasMatrix,
            @JsonProperty("matrixDimensions") Map<String, Integer> matrixDimensions,
            @JsonProperty("matrixExpansionCount") int matrixExpansionCount,
            @JsonProperty("isMatrixPlaceholder") boolean isMatrixPlaceholder,
            @JsonProperty("isReusableCall") boolean isReusableCall,
            @JsonProperty("level") int level
    ) {
    }

    /**
     * 中文说明：needs 环 witness（见证点）。
     * 记录检测到的循环依赖路径，便于安全与合规 review 对齐。
     * 禁止对 YAML anchor 循环 needs 静默通过而不给环检测码。
     */
    public record CycleWitness(
            @JsonProperty("cycleId") String cycleId,
            @JsonProperty("cyclePath") List<String> cyclePath,
            @JsonProperty("entryJob") String entryJob,
            @JsonProperty("detectionMethod") String detectionMethod
    ) {
    }

    /**
     * 中文说明：unknown job 引用。
     * 记录 needs 中引用不存在的 job id 的情况。
     */
    public record UnknownJobRef(
            @JsonProperty("sourceJob") String sourceJob,
            @JsonProperty("refJobId") String refJobId,
            @JsonProperty("message") String message
    ) {
    }

    /**
     * 中文说明：reusable workflow 调用占位。
     * 检测到 uses: ./.github/workflows/ 或 owner/repo/.github/workflows/ 时记录。
     * 不递归解析被调用 workflow，仅作为占位标记。
     */
    public record ReusableCall(
            @JsonProperty("jobId") String jobId,
            @JsonProperty("uses") String uses,
            @JsonProperty("refMasked") boolean refMasked
    ) {
    }
}
