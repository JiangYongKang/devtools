package com.devtools.ghactions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * GitHub Actions Workflow 摘要服务。
 * 职责单源：委托 GhActionsParser 执行 YAML 解析、needs 图分析、环检测、matrix 占位计算，
 * 禁止在 Controller 或适配层复制第二套 job id 相等语义。
 *
 * 静态图 disclaimer：本工具执行静态 needs 分析而非运行队列真值，
 * 不连接 GitHub API，环检测基于 YAML 文本解析结果。
 *
 * 并发批量解析：本服务为无状态 Spring Bean，输入只读，不做持久化，不做写操作，线程安全。
 *
 * 最坏情况 job 数上界：MAX_JOBS，解析阶段已拒绝超限。
 * reusable workflow 引用占位：检测到 uses: 时标记为 REUSABLE_CALL，不递归解析被调用 workflow。
 * matrix 展开启发式：维度乘积 <= MAX_MATRIX_EXPANSION 时计算真实展开数，否则标记为占位。
 * secrets 掩码：启用时将 ${{ secrets.* }} 替换为 [SECURE]，禁止明文回显。
 */
@Service
public class GhActionsService {

    /**
     * 中文说明：单条 workflow 摘要入口。
     * 委托 GhActionsParser 完成解析与分析；failOnCycle=true 时检测到环即抛 NEEDS_CYCLE。
     * 相同 workflow 与选项下 job 图与环 witness 确定（便于安全与合规 review 对齐）。
     *
     * @param workflowId   调用方注入的 workflow 标识
     * @param yamlText     GitHub Actions Workflow YAML 文本
     * @param maskSecrets  true 时对 secrets 上下文掩码
     * @param failOnCycle  true 时检测到 needs 环即阻断
     * @return 摘要结果（永不为 null）
     */
    public GhActionsApiResponse summarize(
            String workflowId, String yamlText, boolean maskSecrets, boolean failOnCycle) {
        GhActionsParser.ParseOptions options = new GhActionsParser.ParseOptions(maskSecrets, failOnCycle);
        GhActionsParser.ParseResult parseResult = GhActionsParser.parse(workflowId, yamlText, options);
        GhActionsParser.SummaryContext ctx = GhActionsParser.analyze(parseResult);
        return ctx.toResponse();
    }

    /**
     * 中文说明：基于已解析的 ParseResult 执行摘要。
     * 用于单测直接构造 ParseResult 时复用，避免重复解析。
     */
    public GhActionsApiResponse summarizeParsed(GhActionsParser.ParseResult parseResult) {
        GhActionsParser.SummaryContext ctx = GhActionsParser.analyze(parseResult);
        return ctx.toResponse();
    }

    /**
     * 中文说明：批量摘要。
     * 对每个请求独立调用 summarize；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定（与输入顺序一致）。
     *
     * 批量条数上界：GhActionsLimits.MAX_BATCH_ITEMS，超过直接抛 SIZE_REJECTED。
     */
    public BatchResult summarizeBatch(List<GhActionsApiRequest> items) {
        if (items == null) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.INVALID_YAML,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > GhActionsLimits.MAX_BATCH_ITEMS) {
            throw new GhActionsException(
                    GhActionsException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + GhActionsLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }

        List<GhActionsApiResponse> results = new ArrayList<>(items.size());
        List<GhActionsBatchApiResponse.BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            GhActionsApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new GhActionsBatchApiResponse.BatchFailure(
                        i,
                        GhActionsException.ErrorCode.INVALID_YAML.name(),
                        "null item"));
                continue;
            }
            try {
                String workflowId = r.workflowId() != null ? r.workflowId() : "workflow-" + i;
                results.add(summarize(
                        workflowId,
                        r.workflowYaml(),
                        r.maskSecretsOrDefault(),
                        r.failOnCycleOrDefault()));
            } catch (GhActionsException ex) {
                results.add(null);
                failures.add(new GhActionsBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：批量摘要结果。
     * 与 GhActionsBatchApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record BatchResult(
            List<GhActionsApiResponse> results,
            List<GhActionsBatchApiResponse.BatchFailure> partialFailures
    ) {
    }
}
