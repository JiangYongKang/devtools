package com.devtools.mongopipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * MongoDB 聚合管道静态分析服务。
 * 职责单源：逐 stage 摘要生成、字段引用闭合检测、未知 stage 警告、顺序建议占位、批量部分失败。
 * 禁止在 Controller 或适配层复制第二套 stage 摘要相等语义。
 *
 * 与任务 183 NoSQL 排版的差异已在 DOC 与包注释中重申：
 * - 183 职责为 JSON 缩进与键排序，不做字段引用语义分析。
 * - 本服务职责为 pipeline 阶段摘要与引用检测，不做 JSON 排版输出。
 * - 两服务命名空间独立，不读取对方包内字段。
 *
 * 与任务 079 全文检索的差异：079 做索引查询，本服务仅做静态分析。
 *
 * 并发批量解析：不做持久化，不做写操作；仅对输入 pipeline 构造只读快照，结果按输入顺序稳定返回。
 */
@Service
public class MongoPipeService {

    /**
     * 中文说明：单条 pipeline 分析入口。
     * stage 数组遍历规则：
     * - 按输入顺序逐个处理，从 index=0 开始
     * - 维护一个可用字段集合，初始为空（表示所有原始文档字段均可用）
     * - 每处理完一个 stage，将该 stage 定义的字段合并到可用集合
     * - 字段路径 $ 前缀规则：$foo 表示引用 foo 字段，$$ 前缀为系统变量忽略
     *
     * 截断与最坏情况 stage 数上界：
     * - 单 stage 字节超 MAX_STAGE_BYTES 时标记 truncated
     * - 复杂 stage（$lookup/$facet 等）嵌套超 COMPLEX_STAGE_DEPTH 时摘要显示 "..."
     * - 最坏情况 stage 数 = MAX_STAGES_PER_PIPELINE，解析阶段已拒绝超限
     *
     * @param pipelineId  调用方注入的 pipeline 标识
     * @param pipelineJson pipeline JSON 数组文本
     * @param failOnError true 时若存在 error 级别诊断则抛异常
     * @return 分析结果（永不为 null）
     */
    public AnalysisResult analyze(String pipelineId, String pipelineJson, boolean failOnError) {
        MongoPipeParser.ParsedPipeline parsed = MongoPipeParser.parse(pipelineId, pipelineJson);
        return analyzeParsed(parsed, failOnError);
    }

    /**
     * 中文说明：基于已解析的 ParsedPipeline 执行静态分析。
     * 用于单测直接构造 ParsedStage 对象时复用。
     */
    public AnalysisResult analyzeParsed(MongoPipeParser.ParsedPipeline parsed, boolean failOnError) {
        if (parsed == null) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.INVALID_JSON,
                    "null pipeline",
                    "parsed must not be null");
        }

        List<MongoPipeApiResponse.Diagnostic> diagnostics = new ArrayList<>(parsed.parseDiagnostics());
        List<MongoPipeApiResponse.StageSummary> summaries = new ArrayList<>();
        List<MongoPipeApiResponse.ReferenceWitness> witnesses = new ArrayList<>();
        List<MongoPipeApiResponse.OrderSuggestion> suggestions = new ArrayList<>();

        Set<String> availableFields = new LinkedHashSet<>();
        int truncatedCount = 0;
        List<Integer> matchIndexes = new ArrayList<>();

        List<MongoPipeParser.ParsedStage> stages = parsed.stages();
        for (int i = 0; i < stages.size(); i++) {
            MongoPipeParser.ParsedStage stage = stages.get(i);
            if (stage.truncated()) {
                truncatedCount++;
            }

            MongoPipeApiResponse.StageSummary summary = generateStageSummary(stage);
            summaries.add(summary);

            checkFieldReferences(stage, availableFields, witnesses);

            availableFields.addAll(stage.definedFields());

            if ("$match".equals(stage.stageName())) {
                matchIndexes.add(i);
            }
        }

        if (matchIndexes.size() > 1) {
            for (int i = 1; i < matchIndexes.size(); i++) {
                int idx = matchIndexes.get(i);
                suggestions.add(new MongoPipeApiResponse.OrderSuggestion(
                        "MERGE_MATCH",
                        idx,
                        matchIndexes.get(0),
                        "考虑将第 " + idx + " 个 $match 与第 " + matchIndexes.get(0) + " 个 $match 合并"));
            }
        }

        boolean hasError = diagnostics.stream().anyMatch(d -> "ERROR".equals(d.severity()));
        if (failOnError && hasError) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.MISSING_REQUIRED_FIELD,
                    "error blocked by failOnError",
                    "error-level count=" + diagnostics.stream().filter(d -> "ERROR".equals(d.severity())).count());
        }

        return new AnalysisResult(
                parsed.pipelineId(),
                MongoPipeLimits.STAGE_TABLE_VERSION,
                MongoPipeLimits.SUMMARY_VERSION,
                stages.size(),
                truncatedCount,
                Collections.unmodifiableList(summaries),
                Collections.unmodifiableList(witnesses),
                Collections.unmodifiableList(suggestions),
                Collections.unmodifiableList(diagnostics),
                !hasError);
    }

    /**
     * 中文说明：批量分析。
     * 对每个请求独立调用 analyze；部分失败时记录 (index, errorCode, message) 到 partialFailures。
     * 并发语义：只读快照，不做写操作，结果顺序稳定。
     */
    public BatchResult analyzeBatch(List<MongoPipeApiRequest> items) {
        if (items == null) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.INVALID_JSON,
                    "null batch",
                    "items must not be null");
        }
        if (items.size() > MongoPipeLimits.MAX_BATCH_ITEMS) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.SIZE_REJECTED,
                    "batch too large",
                    "max=" + MongoPipeLimits.MAX_BATCH_ITEMS + ", actual=" + items.size());
        }
        List<AnalysisResult> results = new ArrayList<>(items.size());
        List<MongoPipeBatchApiResponse.BatchFailure> failures = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            MongoPipeApiRequest r = items.get(i);
            if (r == null) {
                results.add(null);
                failures.add(new MongoPipeBatchApiResponse.BatchFailure(
                        i,
                        MongoPipeException.ErrorCode.INVALID_JSON.name(),
                        "null item"));
                continue;
            }
            try {
                results.add(analyze(r.pipelineId(), r.pipelineJson(), r.failOnError()));
            } catch (MongoPipeException ex) {
                results.add(null);
                failures.add(new MongoPipeBatchApiResponse.BatchFailure(
                        i,
                        ex.getErrorCode().name(),
                        ex.getMessage()));
            }
        }
        return new BatchResult(
                Collections.unmodifiableList(results),
                Collections.unmodifiableList(failures));
    }

    // ------- 内部方法 -------

    /**
     * 中文说明：生成单 stage 可读摘要。
     * 简单 stage（$match/$limit/$skip 等）直接显示关键参数；
     * 复杂 stage（$lookup/$facet/$group）按 COMPLEX_STAGE_DEPTH 控制摘要深度。
     */
    private MongoPipeApiResponse.StageSummary generateStageSummary(MongoPipeParser.ParsedStage stage) {
        String summaryText;
        String category;

        if (stage.meta() != null) {
            category = stage.meta().category().label();
            summaryText = generateSummaryByType(stage);
        } else {
            category = "未知";
            summaryText = stage.stageName() + ": " + truncateForSummary(stage.rawValue().toString(), 60);
        }

        return new MongoPipeApiResponse.StageSummary(
                stage.index(),
                stage.stageName(),
                category,
                summaryText,
                stage.truncated());
    }

    private String generateSummaryByType(MongoPipeParser.ParsedStage stage) {
        String name = stage.stageName();
        JsonNode value = stage.rawValue();
        return switch (name) {
            case "$match" -> "过滤条件: " + summarizeObjectKeys(value, 3);
            case "$project" -> "投影字段: " + summarizeObjectKeys(value, 5);
            case "$addFields", "$set" -> "添加字段: " + summarizeObjectKeys(value, 5);
            case "$unset" -> "移除字段: " + summarizeArrayOrObject(value);
            case "$group" -> "分组: _id=" + summarizeGroupId(value) + ", 累加器: " + summarizeObjectKeys(value, 3, "_id");
            case "$count" -> "计数: " + value.asText();
            case "$sort" -> "排序: " + summarizeObjectKeys(value, 5);
            case "$sortByCount" -> "分组计数排序: " + truncateForSummary(value.toString(), 40);
            case "$limit" -> "限制: " + value.asLong() + " 条";
            case "$skip" -> "跳过: " + value.asLong() + " 条";
            case "$unwind" -> "展开: " + summarizeUnwind(value);
            case "$lookup" -> "关联: " + summarizeLookup(value);
            case "$graphLookup" -> "图关联: from=" + getFieldText(value, "from") + ", as=" + getFieldText(value, "as");
            case "$unionWith" -> "并集: coll=" + getFieldText(value, "coll");
            case "$facet" -> "多面聚合: " + summarizeObjectKeys(value, 4) + " 个输出";
            case "$bucket", "$bucketAuto" -> "分桶: groupBy=" + getFieldText(value, "groupBy");
            case "$replaceRoot", "$replaceWith" -> "替换根文档";
            case "$out" -> "输出到集合: " + value.asText();
            case "$merge" -> "合并到集合: into=" + getFieldText(value, "into");
            case "$sample" -> "随机采样: size=" + value.get("size").asLong();
            default -> name + ": " + truncateForSummary(value.toString(), 60);
        };
    }

    private String summarizeObjectKeys(JsonNode node, int maxKeys) {
        return summarizeObjectKeys(node, maxKeys, null);
    }

    private String summarizeObjectKeys(JsonNode node, int maxKeys, String exclude) {
        if (!node.isObject()) {
            return "{}";
        }
        List<String> keys = new ArrayList<>();
        Iterator<String> it = node.fieldNames();
        while (it.hasNext() && keys.size() < maxKeys) {
            String k = it.next();
            if (exclude != null && exclude.equals(k)) {
                continue;
            }
            keys.add(k);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(", ", keys));
        if (it.hasNext()) {
            sb.append(", ...");
        }
        return sb.toString();
    }

    private String summarizeArrayOrObject(JsonNode node) {
        if (node.isArray()) {
            List<String> items = new ArrayList<>();
            for (int i = 0; i < Math.min(node.size(), 5); i++) {
                items.add(node.get(i).asText());
            }
            return String.join(", ", items) + (node.size() > 5 ? ", ..." : "");
        }
        return summarizeObjectKeys(node, 5);
    }

    private String summarizeGroupId(JsonNode node) {
        JsonNode idNode = node.get("_id");
        if (idNode == null) {
            return "null";
        }
        if (idNode.isTextual()) {
            return truncateForSummary(idNode.asText(), 30);
        }
        if (idNode.isObject()) {
            return "{" + summarizeObjectKeys(idNode, 3) + "}";
        }
        return truncateForSummary(idNode.toString(), 30);
    }

    private String summarizeUnwind(JsonNode node) {
        if (node.isTextual()) {
            return node.asText();
        }
        if (node.isObject()) {
            return getFieldText(node, "path");
        }
        return "?";
    }

    private String summarizeLookup(JsonNode node) {
        if (!node.isObject()) {
            return "?";
        }
        String from = getFieldText(node, "from");
        String as = getFieldText(node, "as");
        String localField = getFieldText(node, "localField");
        String foreignField = getFieldText(node, "foreignField");
        if (localField != null && foreignField != null) {
            return "from=" + from + ", local=" + localField + ", foreign=" + foreignField + ", as=" + as;
        }
        return "from=" + from + ", as=" + as;
    }

    private String getFieldText(JsonNode node, String field) {
        JsonNode f = node.get(field);
        return f != null ? f.asText() : "?";
    }

    private String truncateForSummary(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        if (text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen) + "...";
    }

    /**
     * 中文说明：字段引用闭合检测。
     * 检查当前 stage 引用的每个字段是否在之前的 availableFields 中存在。
     * 初始 availableFields 为空表示保守检测：仅检测后续 stage 对前面定义字段的引用。
     * 原始文档字段不做检测（视为隐式可用）。
     */
    private void checkFieldReferences(
            MongoPipeParser.ParsedStage stage,
            Set<String> availableFields,
            List<MongoPipeApiResponse.ReferenceWitness> witnesses) {

        if (stage.index() == 0) {
            return;
        }

        Set<String> referenced = stage.referencedFields();
        for (String fieldPath : referenced) {
            String baseField = getBaseField(fieldPath);
            if (availableFields.isEmpty()) {
                continue;
            }
            if (!availableFields.contains(baseField) && !isSystemField(baseField)) {
                witnesses.add(new MongoPipeApiResponse.ReferenceWitness(
                        stage.index(),
                        stage.stageName(),
                        fieldPath,
                        "WARNING",
                        "字段 '" + fieldPath + "' 可能未在之前的 stage 输出中定义"));
            }
        }
    }

    private String getBaseField(String fieldPath) {
        int dotIdx = fieldPath.indexOf('.');
        if (dotIdx > 0) {
            return fieldPath.substring(0, dotIdx);
        }
        return fieldPath;
    }

    private boolean isSystemField(String field) {
        return "_id".equals(field);
    }

    // ------- 内部记录类型 -------

    /**
     * 中文说明：单条 pipeline 分析结果。
     * 与 MongoPipeApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record AnalysisResult(
            String pipelineId,
            String stageTableVersion,
            String summaryVersion,
            int stageCount,
            int truncatedCount,
            List<MongoPipeApiResponse.StageSummary> stageSummaries,
            List<MongoPipeApiResponse.ReferenceWitness> referenceWitnesses,
            List<MongoPipeApiResponse.OrderSuggestion> orderSuggestions,
            List<MongoPipeApiResponse.Diagnostic> diagnostics,
            boolean success) {
    }

    /**
     * 中文说明：批量分析结果。
     * 与 MongoPipeBatchApiResponse 一一对应。
     */
    public record BatchResult(
            List<AnalysisResult> results,
            List<MongoPipeBatchApiResponse.BatchFailure> partialFailures) {
    }
}
