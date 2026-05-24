package com.devtools.ansiblepb;

import java.util.List;
import java.util.Map;

/**
 * Ansible Playbook 摘要响应体（单文件）。
 * 字段覆盖 play 摘要、展平 task 列表、module 统计、notify/handler 边、include 循环 witness。
 * 相同 playbook 与选项下 task 展平列表确定排序，便于 review 对齐。
 *
 * 与 ansible-lint 输出差异：
 * - ansible-lint 做语法与最佳实践检查，本输出做结构摘要与审计对齐
 * - 本输出不包含 vault 解密后变量真值，敏感字段均已掩码
 * - taskPath 为展平路径，格式如 "play[0]/tasks[2]/include[1]/tasks[0]"
 */
public record AnsiblePbApiResponse(
        String playbookId,
        String moduleTableVersion,
        String summaryVersion,
        int playCount,
        int totalTaskCount,
        int handlerCount,
        int truncatedTaskCount,
        List<PlaySummary> playSummaries,
        List<TaskSummary> flatTasks,
        Map<String, Integer> moduleStats,
        List<HandlerEdge> handlerEdges,
        List<IncludeWitness> includeWitnesses,
        List<Diagnostic> diagnostics,
        boolean success) {

    /**
     * 中文说明：Play 摘要。
     * 包含 play 名称、hosts、task 数、handler 数。
     * 输出顺序与 playbook 输入顺序一致。
     */
    public record PlaySummary(
            int playIndex,
            String playName,
            String hosts,
            int taskCount,
            int handlerCount,
            boolean become,
            List<String> tags) {
    }

    /**
     * 中文说明：Task 摘要。
     * taskPath 为展平路径，格式如 "play[0]/tasks[2]/include[1]/tasks[0]"。
     * 并列稳定键为 (playIndex, includeDepth, taskIndex) 三元组。
     * module 占位为检测到的 module 名（可能为 FQCN）。
     * become/tags/when 条件占位为是否存在标记，不含具体值。
     */
    public record TaskSummary(
            String taskPath,
            int playIndex,
            int includeDepth,
            int taskIndex,
            String taskName,
            String module,
            String moduleCategory,
            boolean hasBecome,
            boolean hasWhen,
            boolean hasTags,
            boolean hasNotify,
            boolean hasLoop,
            boolean truncated,
            String includeFileRef) {
    }

    /**
     * 中文说明：Notify/Handler 边。
     * 表示某 task notify 了某个 handler，handler 位于某个 play。
     * 用于审计变更通知链路是否完整。
     */
    public record HandlerEdge(
            String fromTaskPath,
            String handlerName,
            int handlerPlayIndex,
            String message) {
    }

    /**
     * 中文说明：Include 见证。
     * 记录 include 路径、深度、是否循环。
     * INCLUDE_LOOP 级别为 ERROR，禁止静默通过。
     */
    public record IncludeWitness(
            String fileRef,
            int depth,
            String severity,
            String message) {
    }

    /**
     * 中文说明：通用诊断条目。
     * code 用于与 DOC 错误体字段对齐；severity 取值 WARNING 或 ERROR。
     * 包含 PARSE_FAILED、INCLUDE_LOOP、INCLUDE_DEPTH_EXCEEDED、VAULT_MASKED 等。
     */
    public record Diagnostic(
            String code,
            String severity,
            String location,
            String message) {
    }
}
