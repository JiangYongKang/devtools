package com.devtools.jenkinsfile;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Jenkinsfile 解析 HTTP 响应体。
 * 包含 stage 树、parallel witness、agent 占位与诊断信息。
 *
 * 字段命名空间与其他任务无复写：
 * - 使用 stageTree/parallelWitnesses/agentPlaceholders/diagnostics 字段
 */
public record JenkinsfileApiResponse(
        @JsonProperty("fileId") String fileId,
        @JsonProperty("dslSubsetVersion") String dslSubsetVersion,
        @JsonProperty("parseRulesVersion") String parseRulesVersion,
        @JsonProperty("pipelineType") String pipelineType,
        @JsonProperty("stageTree") List<StageNode> stageTree,
        @JsonProperty("parallelWitnesses") List<ParallelWitness> parallelWitnesses,
        @JsonProperty("agentPlaceholders") List<AgentPlaceholder> agentPlaceholders,
        @JsonProperty("whenPlaceholders") List<WhenPlaceholder> whenPlaceholders,
        @JsonProperty("postPlaceholders") List<PostPlaceholder> postPlaceholders,
        @JsonProperty("totalStages") int totalStages,
        @JsonProperty("maxParallelDepth") int maxParallelDepth,
        @JsonProperty("totalSteps") int totalSteps,
        @JsonProperty("fileBytes") int fileBytes,
        @JsonProperty("diagnostics") List<Diagnostic> diagnostics,
        @JsonProperty("success") boolean success
) {
    /**
     * 中文说明：stage 树节点。
     * 每个节点包含 stage 名、子 stage、parallel 标记、步骤计数等信息。
     * 最坏情况 stage 数上界：MAX_STAGES，解析阶段已拒绝超限。
     */
    public record StageNode(
            @JsonProperty("stageName") String stageName,
            @JsonProperty("hasAgent") boolean hasAgent,
            @JsonProperty("hasWhen") boolean hasWhen,
            @JsonProperty("hasPost") boolean hasPost,
            @JsonProperty("hasParallel") boolean hasParallel,
            @JsonProperty("stepCount") int stepCount,
            @JsonProperty("lineNumber") Integer lineNumber,
            @JsonProperty("children") List<StageNode> children
    ) {
    }

    /**
     * 中文说明：parallel 见证点。
     * 记录 parallel 块的位置、分支数、嵌套深度等信息。
     * 用于 parallel 嵌套超限检测与治理。
     */
    public record ParallelWitness(
            @JsonProperty("path") String path,
            @JsonProperty("branchCount") int branchCount,
            @JsonProperty("depth") int depth,
            @JsonProperty("lineNumber") Integer lineNumber
    ) {
    }

    /**
     * 中文说明：agent 占位信息。
     * 记录 agent 声明的位置与类型（any/none/label/docker/kubernetes 等）。
     * 不输出具体 label 值，仅做占位标记。
     */
    public record AgentPlaceholder(
            @JsonProperty("path") String path,
            @JsonProperty("agentType") String agentType,
            @JsonProperty("lineNumber") Integer lineNumber
    ) {
    }

    /**
     * 中文说明：when 条件占位信息。
     * 记录 when 块的位置与分支类型，不输出具体条件表达式。
     */
    public record WhenPlaceholder(
            @JsonProperty("path") String path,
            @JsonProperty("lineNumber") Integer lineNumber
    ) {
    }

    /**
     * 中文说明：post 动作占位信息。
     * 记录 post 块的位置与动作类型（always/success/failure 等）。
     */
    public record PostPlaceholder(
            @JsonProperty("path") String path,
            @JsonProperty("postType") String postType,
            @JsonProperty("lineNumber") Integer lineNumber
    ) {
    }

    /**
     * 中文说明：诊断信息列表。
     * 包含：子集外构造提示、credentials 掩码提示、解析过程中的非阻断性问题。
     * severity 分级：ERROR / WARNING / INFO，禁止将 warning 与 error 混为同一级别。
     */
    public record Diagnostic(
            @JsonProperty("code") String code,
            @JsonProperty("severity") String severity,
            @JsonProperty("message") String message,
            @JsonProperty("lineNumber") Integer lineNumber
    ) {
    }
}
