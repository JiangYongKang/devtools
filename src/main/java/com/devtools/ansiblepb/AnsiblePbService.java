package com.devtools.ansiblepb;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

/**
 * Ansible Playbook 摘要服务。
 * 职责单源：task 展平、module 统计、handler 图构建、include 循环见证输出。
 * 禁止在 Controller 或适配层复制第二套 task 路径相等语义。
 *
 * 与 ansible-lint 的差异已在注释与 DOC 一致：
 * - ansible-lint 做语法与最佳实践检查，本服务做结构摘要与审计对齐
 * - 本服务不执行 ansible-playbook --check，不连接远程主机
 * - 本服务仅做 vault 掩码，不做解密
 *
 * 并发批量解析：仅对输入构造只读快照，不做写操作，结果按输入顺序稳定返回。
 */
@Service
public class AnsiblePbService {

    /**
     * 中文说明：单 playbook 摘要入口。
     * task 展平规则：
     * - 按 play 顺序处理，pre_tasks -> tasks -> post_tasks
     * - include_tasks/import_tasks 递归展开，深度守卫 MAX_INCLUDE_DEPTH
     * - 并列稳定键为 (playIndex, includeDepth, taskIndex) 三元组
     *
     * 最坏情况 task 数上界：MAX_TOTAL_TASKS，解析阶段已拒绝超限。
     *
     * @param playbookId   调用方注入的 playbook 标识
     * @param playbookYaml playbook YAML 文本
     * @param includedFiles 包含的外部文件列表
     * @param failOnError  true 时若存在 ERROR 级别诊断则抛异常
     * @return 摘要结果（永不为 null）
     */
    public SummaryResult summarize(
            String playbookId,
            String playbookYaml,
            List<AnsiblePbApiRequest.IncludedFile> includedFiles,
            boolean failOnError) {

        Map<String, String> includedMap = new HashMap<>();
        if (includedFiles != null) {
            for (AnsiblePbApiRequest.IncludedFile f : includedFiles) {
                if (f.fileRef() != null && f.fileContent() != null) {
                    includedMap.put(f.fileRef(), f.fileContent());
                }
            }
        }

        AnsiblePbParser.ParsedPlaybook parsed = AnsiblePbParser.parse(playbookId, playbookYaml, includedMap);
        return summarizeParsed(parsed, failOnError);
    }

    /**
     * 中文说明：基于已解析的 ParsedPlaybook 生成摘要。
     * 用于单测直接构造 ParsedPlaybook 对象时复用。
     */
    public SummaryResult summarizeParsed(
            AnsiblePbParser.ParsedPlaybook parsed,
            boolean failOnError) {

        if (parsed == null) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.INVALID_YAML,
                    "null playbook",
                    "parsed must not be null");
        }

        List<AnsiblePbApiResponse.Diagnostic> diagnostics = new ArrayList<>(parsed.diagnostics());

        List<AnsiblePbApiResponse.PlaySummary> playSummaries = new ArrayList<>();
        List<AnsiblePbApiResponse.TaskSummary> flatTasks = new ArrayList<>();
        Map<String, Integer> moduleStats = new LinkedHashMap<>();
        List<AnsiblePbApiResponse.HandlerEdge> handlerEdges = new ArrayList<>();
        List<AnsiblePbApiResponse.IncludeWitness> includeWitnesses = new ArrayList<>();

        int totalTaskCount = 0;
        int totalHandlerCount = 0;
        int truncatedTaskCount = 0;

        Map<String, Integer> handlerPlayIndexMap = new HashMap<>();

        for (AnsiblePbParser.ParsedPlay play : parsed.plays()) {
            List<String> playTags = new ArrayList<>(play.tags());

            playSummaries.add(new AnsiblePbApiResponse.PlaySummary(
                    play.playIndex(),
                    play.playName(),
                    play.hosts(),
                    play.tasks().size(),
                    play.handlers().size(),
                    play.become(),
                    Collections.unmodifiableList(playTags)));

            for (AnsiblePbParser.ParsedHandler handler : play.handlers()) {
                handlerPlayIndexMap.put(handler.handlerName(), play.playIndex());
                totalHandlerCount++;
            }

            for (AnsiblePbParser.ParsedTask task : play.tasks()) {
                flatTasks.add(toTaskSummary(task));
                totalTaskCount++;

                if (task.truncated()) {
                    truncatedTaskCount++;
                }

                String module = task.module();
                moduleStats.merge(module, 1, Integer::sum);

                if (task.includeFileRef() != null) {
                    includeWitnesses.add(new AnsiblePbApiResponse.IncludeWitness(
                            task.includeFileRef(),
                            task.includeDepth(),
                            "INFO",
                            "included from " + task.includeFileRef()));
                }

                for (String notifyHandler : task.notifyHandlers()) {
                    Integer handlerPlayIdx = handlerPlayIndexMap.get(notifyHandler);
                    handlerEdges.add(new AnsiblePbApiResponse.HandlerEdge(
                            task.taskPath(),
                            notifyHandler,
                            handlerPlayIdx != null ? handlerPlayIdx : -1,
                            handlerPlayIdx != null ? "handler found" : "handler not found"));
                }
            }
        }

        boolean hasError = diagnostics.stream().anyMatch(d -> "ERROR".equals(d.severity()));
        if (failOnError && hasError) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.MISSING_REQUIRED_FIELD,
                    "error blocked by failOnError",
                    "error-level count=" + diagnostics.stream().filter(d -> "ERROR".equals(d.severity())).count());
        }

        return new SummaryResult(
                parsed.playbookId(),
                AnsiblePbLimits.MODULE_TABLE_VERSION,
                AnsiblePbLimits.SUMMARY_VERSION,
                parsed.plays().size(),
                totalTaskCount,
                totalHandlerCount,
                truncatedTaskCount,
                Collections.unmodifiableList(playSummaries),
                Collections.unmodifiableList(flatTasks),
                Collections.unmodifiableMap(moduleStats),
                Collections.unmodifiableList(handlerEdges),
                Collections.unmodifiableList(includeWitnesses),
                Collections.unmodifiableList(diagnostics),
                !hasError);
    }

    /**
     * 中文说明：批量摘要。
     * 对每个请求独立调用 summarize；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     */
    public BatchResult summarizeBatch(List<AnsiblePbApiRequest> items) {
        if (items == null) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.INVALID_YAML,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > AnsiblePbLimits.MAX_BATCH_ITEMS) {
            throw new AnsiblePbException(
                    AnsiblePbException.ErrorCode.BATCH_TOO_LARGE,
                    "batch too large",
                    "max=" + AnsiblePbLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<SummaryResult> results = new ArrayList<>(items.size());
        List<AnsiblePbBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            AnsiblePbApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new AnsiblePbBatchApiResponse.BatchFailure(
                        i,
                        AnsiblePbException.ErrorCode.INVALID_YAML.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(summarize(r.playbookId(), r.playbookYaml(), r.includedFiles(), r.failOnError()));
            } catch (AnsiblePbException ex) {
                results.add(null);
                failures.add(new AnsiblePbBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    private AnsiblePbApiResponse.TaskSummary toTaskSummary(AnsiblePbParser.ParsedTask task) {
        return new AnsiblePbApiResponse.TaskSummary(
                task.taskPath(),
                task.playIndex(),
                task.includeDepth(),
                task.taskIndex(),
                task.taskName(),
                task.module(),
                task.moduleCategory(),
                task.hasBecome(),
                task.hasWhen(),
                task.hasTags(),
                task.hasNotify(),
                task.hasLoop(),
                task.truncated(),
                task.includeFileRef());
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：单 playbook 摘要结果。
     * 与 AnsiblePbApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record SummaryResult(
            String playbookId,
            String moduleTableVersion,
            String summaryVersion,
            int playCount,
            int totalTaskCount,
            int handlerCount,
            int truncatedTaskCount,
            List<AnsiblePbApiResponse.PlaySummary> playSummaries,
            List<AnsiblePbApiResponse.TaskSummary> flatTasks,
            Map<String, Integer> moduleStats,
            List<AnsiblePbApiResponse.HandlerEdge> handlerEdges,
            List<AnsiblePbApiResponse.IncludeWitness> includeWitnesses,
            List<AnsiblePbApiResponse.Diagnostic> diagnostics,
            boolean success) {
    }

    /**
     * 中文说明：批量摘要结果。
     * 与 AnsiblePbBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<SummaryResult> results,
            List<AnsiblePbBatchApiResponse.BatchFailure> partialFailures) {
    }
}
