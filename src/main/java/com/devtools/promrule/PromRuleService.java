package com.devtools.promrule;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

/**
 * Prometheus 告警规则静态分析服务。
 * 职责单源：PromQL 摘要生成、label matcher 列表提取、高 cardinality 风险检测、批量部分失败。
 * 禁止在 Controller 或适配层复制第二套 label matcher 相等语义。
 *
 * 高 cardinality 启发式规则：
 * - label matcher 数量 > HIGH_CARD_LABEL_COUNT_THRESHOLD 时触发
 * - 包含正则 matcher (=~ / !=~) 且未指定 job/instance 标签时触发
 * - 未指定任何 matcher 的裸指标名（如 up）视为高风险
 *
 * recording rule 占位策略：NAME_AND_SUMMARY_ONLY，仅记录规则名与表达式摘要，不展开计算。
 * 并发批量解析：不做持久化，不做写操作；仅对输入规则构造只读快照，结果按输入顺序稳定返回。
 *
 * 静态解析 disclaimer：本服务仅做表达式文本静态分析，不连接 Prometheus 做实时 series 采样。
 */
@Service
public class PromRuleService {

    /**
     * 中文说明：单条规则分析入口。
     * failOnError=true 时若存在 ERROR 级别诊断则整体抛出异常。
     *
     * PromQL 子集边界：
     * - 支持指标名 + label matcher、函数调用、聚合 by/without、二元操作
     * - 不支持复杂运算符优先级、offset、@ 修饰符（记录 UNSUPPORTED_SYNTAX 警告）
     * 字符串转义：仅支持 \" 转义双引号，不支持其他转义序列
     * 最坏情况 expr 长度上界：MAX_EXPR_BYTES，解析阶段已拒绝超限
     *
     * @param ruleId      调用方注入的规则标识
     * @param exprText    PromQL 表达式文本
     * @param ruleType    规则类型：ALERTING 或 RECORDING
     * @param failOnError true 时若存在 error 级别诊断则抛异常
     * @return 分析结果（永不为 null）
     */
    public AnalysisResult analyze(String ruleId, String exprText,
                                  PromRuleApiRequest.RuleType ruleType,
                                  boolean failOnError) {
        PromRuleParser.ParsedExpr parsed = PromRuleParser.parse(ruleId, exprText);
        return analyzeParsed(parsed, ruleType, failOnError);
    }

    /**
     * 中文说明：基于已解析的 ParsedExpr 执行静态分析。
     * 用于单测直接构造 ParsedExpr 对象时复用。
     */
    public AnalysisResult analyzeParsed(PromRuleParser.ParsedExpr parsed,
                                        PromRuleApiRequest.RuleType ruleType,
                                        boolean failOnError) {
        if (parsed == null) {
            throw new PromRuleException(
                    PromRuleException.ErrorCode.NULL_INPUT,
                    "null parsed expr",
                    "parsed must not be null");
        }

        List<PromRuleApiResponse.Diagnostic> diagnostics = new ArrayList<>(parsed.parseDiagnostics());
        List<PromRuleApiResponse.FunctionWitness> functionWitnesses = new ArrayList<>();

        for (PromRuleParser.FunctionCall fc : parsed.functionCalls()) {
            functionWitnesses.add(new PromRuleApiResponse.FunctionWitness(
                    fc.name(),
                    fc.category(),
                    fc.position(),
                    fc.hasTimeWindow(),
                    fc.description()));
        }

        checkHighCardinality(parsed.labelMatchers(), diagnostics);

        if (ruleType == PromRuleApiRequest.RuleType.RECORDING) {
            diagnostics.add(new PromRuleApiResponse.Diagnostic(
                    "RECORDING_RULE",
                    "INFO",
                    0,
                    "recording rule strategy: " + PromRuleLimits.RECORDING_RULE_STRATEGY));
        }

        boolean hasError = diagnostics.stream().anyMatch(d -> "ERROR".equals(d.severity()));
        if (failOnError && hasError) {
            throw new PromRuleException(
                    PromRuleException.ErrorCode.INVALID_EXPR,
                    "error blocked by failOnError",
                    "error-level count=" + diagnostics.stream().filter(d -> "ERROR".equals(d.severity())).count());
        }

        PromRuleApiResponse.ExprSummary exprSummary = new PromRuleApiResponse.ExprSummary(
                parsed.metricName(),
                parsed.aggregateBy(),
                parsed.aggregateWithout(),
                parsed.timeWindow(),
                parsed.hasSubquery(),
                parsed.readableSummary());

        return new AnalysisResult(
                parsed.ruleId(),
                PromRuleLimits.FUNCTION_TABLE_VERSION,
                PromRuleLimits.SUMMARY_VERSION,
                parsed.truncated(),
                exprSummary,
                Collections.unmodifiableList(parsed.labelMatchers()),
                Collections.unmodifiableList(functionWitnesses),
                Collections.unmodifiableList(diagnostics),
                !hasError);
    }

    /**
     * 中文说明：高 cardinality 启发式检测。
     * 触发条件（任一满足即警告）：
     * 1. label matcher 数量 > HIGH_CARD_LABEL_COUNT_THRESHOLD
     * 2. 包含正则 matcher 且未指定 job/instance 标签
     * 3. 未指定任何 matcher 的裸指标名
     *
     * 警告级别：WARNING，不阻塞解析，仅提示风险。
     */
    private void checkHighCardinality(
            List<PromRuleApiResponse.LabelMatcher> matchers,
            List<PromRuleApiResponse.Diagnostic> diagnostics) {

        if (matchers.isEmpty()) {
            diagnostics.add(new PromRuleApiResponse.Diagnostic(
                    "HIGH_CARDINALITY",
                    "WARNING",
                    0,
                    "高 cardinality 风险：未指定任何 label matcher，可能匹配全量 series"));
            return;
        }

        if (matchers.size() > PromRuleLimits.HIGH_CARD_LABEL_COUNT_THRESHOLD) {
            diagnostics.add(new PromRuleApiResponse.Diagnostic(
                    "HIGH_CARDINALITY",
                    "WARNING",
                    0,
                    "高 cardinality 风险：label matcher 数量 " + matchers.size() +
                            " 超过阈值 " + PromRuleLimits.HIGH_CARD_LABEL_COUNT_THRESHOLD));
        }

        boolean hasRegexMatcher = matchers.stream().anyMatch(PromRuleApiResponse.LabelMatcher::isRegex);
        boolean hasJob = matchers.stream().anyMatch(m -> "job".equals(m.labelName()));
        boolean hasInstance = matchers.stream().anyMatch(m -> "instance".equals(m.labelName()));

        if (hasRegexMatcher && !hasJob && !hasInstance) {
            diagnostics.add(new PromRuleApiResponse.Diagnostic(
                    "HIGH_CARDINALITY",
                    "WARNING",
                    0,
                    "高 cardinality 风险：使用正则 matcher 但未限定 job/instance，可能产生大量 series"));
        }
    }

    /**
     * 中文说明：批量分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     * 体量拒绝：批量条数超 MAX_RULES_PER_BATCH 或总字节超 MAX_BATCH_TOTAL_BYTES 时直接拒绝。
     */
    public BatchResult analyzeBatch(List<PromRuleApiRequest> items) {
        if (items == null) {
            throw new PromRuleException(
                    PromRuleException.ErrorCode.NULL_INPUT,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > PromRuleLimits.MAX_RULES_PER_BATCH) {
            throw new PromRuleException(
                    PromRuleException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + PromRuleLimits.MAX_RULES_PER_BATCH + ", actual=" + items.size());
        }

        int totalBytes = 0;
        for (PromRuleApiRequest item : items) {
            if (item != null && item.exprText() != null) {
                totalBytes += item.exprText().getBytes().length;
            }
        }
        if (totalBytes > PromRuleLimits.MAX_BATCH_TOTAL_BYTES) {
            throw new PromRuleException(
                    PromRuleException.ErrorCode.SIZE_REJECTED,
                    "batch total bytes too large",
                    "max=" + PromRuleLimits.MAX_BATCH_TOTAL_BYTES + ", actual=" + totalBytes);
        }

        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<BatchFailure> failures = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            PromRuleApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new BatchFailure(i, PromRuleException.ErrorCode.NULL_INPUT.name(), "null item"));
                continue;
            }
            try {
                PromRuleApiRequest.RuleType ruleType = r.ruleType() != null ?
                        r.ruleType() : PromRuleApiRequest.RuleType.ALERTING;
                results.add(analyze(r.ruleId(), r.exprText(), ruleType, r.failOnError()));
            } catch (PromRuleException ex) {
                results.add(null);
                failures.add(new BatchFailure(i, ex.getErrorCode().name(), ex.getMessage()));
            }
        }

        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    /**
     * 中文说明：单条规则分析结果。
     * 与 PromRuleApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record AnalysisResult(
            String ruleId,
            String functionTableVersion,
            String summaryVersion,
            boolean exprTruncated,
            PromRuleApiResponse.ExprSummary exprSummary,
            List<PromRuleApiResponse.LabelMatcher> labelMatchers,
            List<PromRuleApiResponse.FunctionWitness> functionWitnesses,
            List<PromRuleApiResponse.Diagnostic> diagnostics,
            boolean success) {
    }

    /**
     * 中文说明：批量分析失败记录。
     * 与 PromRuleBatchApiResponse.BatchFailure 一一对应。
     */
    public record BatchFailure(
            int index,
            String errorCode,
            String message) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 PromRuleBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<BatchFailure> partialFailures) {
    }
}
