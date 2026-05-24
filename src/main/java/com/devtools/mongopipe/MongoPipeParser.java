package com.devtools.mongopipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * MongoDB 聚合管道解析器。
 * 仅接受标准 MongoDB pipeline JSON 数组格式，输出 ParsedPipeline 对象。
 * 解析职责仅为文本→对象转换与结构校验，字段引用闭合检测由 Service 层完成。
 *
 * 标准 pipeline 格式（JSON 数组）：
 * [
 *   { "$match": { "status": "A" } },
 *   { "$group": { "_id": "$cust_id", "total": { "$sum": "$amount" } } },
 *   { "$sort": { "total": -1 } }
 * ]
 *
 * 与任务 183 NoSQL 排版的差异：
 * - 183 处理任意 JSON 文本的词法与缩进；本任务仅处理 pipeline 数组语义。
 * - 183 保留键顺序选项；本任务不做排版输出，仅做结构解析。
 * - 两包禁止跨包复写解析逻辑。
 */
public final class MongoPipeParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MongoPipeParser() {
    }

    /**
     * 中文说明：解析 pipeline JSON 文本为 ParsedPipeline 对象。
     * 解析阶段检查：
     * - JSON 数组结构合法性
     * - stage 数是否超 MAX_STAGES_PER_PIPELINE
     * - 单 stage 字节数是否超 MAX_STAGE_BYTES（截断标记）
     * - 每个 stage 是否为单键对象
     * - $lookup 是否缺 as 字段（ERROR，不静默通过）
     *
     * 字段路径 $ 前缀规则：
     * - 以 $ 开头的字符串视为字段引用（如 "$cust_id" 引用 cust_id 字段）
     * - $$ 开头为系统变量（如 "$$ROOT"），不做普通字段引用检测
     * - 嵌套表达式中的字段路径递归提取
     *
     * 最坏情况 stage 数上界：MAX_STAGES_PER_PIPELINE，解析阶段已拒绝超限。
     *
     * @param pipelineId   调用方注入的 pipeline 标识
     * @param pipelineJson pipeline JSON 数组文本
     * @return 解析后的 ParsedPipeline，永不为 null
     */
    public static ParsedPipeline parse(String pipelineId, String pipelineJson) {
        if (pipelineJson == null || pipelineJson.isBlank()) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.INVALID_JSON,
                    "empty pipeline text",
                    "pipelineJson must not be empty");
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(pipelineJson);
        } catch (JsonProcessingException ex) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.INVALID_JSON,
                    "invalid JSON",
                    ex.getOriginalMessage() == null ? "malformed JSON" : ex.getOriginalMessage());
        }
        if (root == null || !root.isArray()) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.INVALID_JSON,
                    "pipeline must be JSON array",
                    "root must be array");
        }
        if (root.size() > MongoPipeLimits.MAX_STAGES_PER_PIPELINE) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.SIZE_REJECTED,
                    "too many stages",
                    "max=" + MongoPipeLimits.MAX_STAGES_PER_PIPELINE + ", actual=" + root.size());
        }

        List<ParsedStage> stages = new ArrayList<>(root.size());
        List<MongoPipeApiResponse.Diagnostic> diagnostics = new ArrayList<>();

        for (int i = 0; i < root.size(); i++) {
            JsonNode stageNode = root.get(i);
            ParsedStage ps = parseStage(i, stageNode, diagnostics);
            stages.add(ps);
        }

        return new ParsedPipeline(
                pipelineId,
                Collections.unmodifiableList(stages),
                Collections.unmodifiableList(diagnostics));
    }

    /**
     * 中文说明：解析单个 stage。
     * stage 必须是单键对象，键名为 stage 名（如 "$match"）。
     * 单 stage 字节数超 MAX_STAGE_BYTES 时标记 truncated。
     * $lookup 缺 as 字段时记录 MISSING_REQUIRED_FIELD（ERROR 级别）。
     */
    private static ParsedStage parseStage(
            int index, JsonNode stageNode,
            List<MongoPipeApiResponse.Diagnostic> diagnostics) {
        if (!stageNode.isObject()) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.INVALID_STAGE_SHAPE,
                    "stage must be object",
                    "stage index=" + index);
        }
        Iterator<String> fieldNames = stageNode.fieldNames();
        if (!fieldNames.hasNext()) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.INVALID_STAGE_SHAPE,
                    "empty stage object",
                    "stage index=" + index);
        }
        String stageName = fieldNames.next();
        if (fieldNames.hasNext()) {
            throw new MongoPipeException(
                    MongoPipeException.ErrorCode.INVALID_STAGE_SHAPE,
                    "stage must have single key",
                    "stage index=" + index + ", keys=" + stageNode.size());
        }

        JsonNode stageValue = stageNode.get(stageName);
        boolean truncated = false;
        try {
            String stageJsonStr = MAPPER.writeValueAsString(stageNode);
            if (stageJsonStr.getBytes().length > MongoPipeLimits.MAX_STAGE_BYTES) {
                truncated = true;
                diagnostics.add(new MongoPipeApiResponse.Diagnostic(
                        MongoPipeException.ErrorCode.DEPTH_TRUNCATED.name(),
                        "WARNING",
                        index,
                        "stage bytes exceeded max=" + MongoPipeLimits.MAX_STAGE_BYTES));
            }
        } catch (JsonProcessingException e) {
            // 忽略，不影响解析
        }

        StageSupportTable.StageMeta meta = StageSupportTable.lookup(stageName);
        if (meta == null) {
            diagnostics.add(new MongoPipeApiResponse.Diagnostic(
                    MongoPipeException.ErrorCode.UNKNOWN_STAGE.name(),
                    "WARNING",
                    index,
                    "unknown stage: " + stageName));
        }

        if ("$lookup".equals(stageName)) {
            validateLookup(index, stageValue, diagnostics);
        }

        Set<String> definedFields = extractDefinedFields(stageName, stageValue);
        Set<String> referencedFields = extractReferencedFields(stageValue);

        return new ParsedStage(
                index,
                stageName,
                stageValue,
                meta,
                truncated,
                Collections.unmodifiableSet(definedFields),
                Collections.unmodifiableSet(referencedFields));
    }

    /**
     * 中文说明：验证 $lookup 必填字段。
     * 禁止对 $lookup 缺 as 静默通过，必须记录 ERROR。
     */
    private static void validateLookup(
            int index, JsonNode lookupValue,
            List<MongoPipeApiResponse.Diagnostic> diagnostics) {
        if (!lookupValue.isObject()) {
            return;
        }
        if (!lookupValue.hasNonNull("as")) {
            diagnostics.add(new MongoPipeApiResponse.Diagnostic(
                    MongoPipeException.ErrorCode.MISSING_REQUIRED_FIELD.name(),
                    "ERROR",
                    index,
                    "$lookup missing required field 'as'"));
        }
        if (!lookupValue.hasNonNull("from")) {
            diagnostics.add(new MongoPipeApiResponse.Diagnostic(
                    MongoPipeException.ErrorCode.MISSING_REQUIRED_FIELD.name(),
                    "ERROR",
                    index,
                    "$lookup missing required field 'from'"));
        }
    }

    /**
     * 中文说明：提取 stage 定义的输出字段集合。
     * - $project/$addFields/$set：顶层键名
     * - $group：除 _id 外的累加器键名
     * - $lookup：as 字段
     * - 其他：空集合（不新增已知字段）
     */
    private static Set<String> extractDefinedFields(String stageName, JsonNode stageValue) {
        Set<String> fields = new LinkedHashSet();
        if (!stageValue.isObject()) {
            return fields;
        }
        switch (stageName) {
            case "$project":
            case "$addFields":
            case "$set":
                Iterator<String> projFields = stageValue.fieldNames();
                while (projFields.hasNext()) {
                    String f = projFields.next();
                    JsonNode v = stageValue.get(f);
                    if (v.isBoolean() && !v.booleanValue()) {
                        continue;
                    }
                    if (v.isNumber() && v.intValue() == 0) {
                        continue;
                    }
                    fields.add(f);
                }
                break;
            case "$group":
                Iterator<String> groupFields = stageValue.fieldNames();
                while (groupFields.hasNext()) {
                    String f = groupFields.next();
                    if (!"_id".equals(f)) {
                        fields.add(f);
                    }
                }
                break;
            case "$lookup":
                if (stageValue.hasNonNull("as")) {
                    fields.add(stageValue.get("as").asText());
                }
                break;
            case "$count":
                if (stageValue.isTextual()) {
                    fields.add(stageValue.asText());
                }
                break;
            case "$unset":
                // $unset 移除字段，不在此处理
                break;
            default:
                break;
        }
        return fields;
    }

    /**
     * 中文说明：递归提取 stage 中引用的字段路径。
     * 字段路径 $ 前缀规则：
     * - "$foo" → foo（去掉前缀 $）
     * - "$foo.bar" → foo.bar
     * - "$$ROOT" → 忽略（系统变量）
     * - 非 $ 开头字符串 → 忽略（字面量）
     */
    private static Set<String> extractReferencedFields(JsonNode node) {
        Set<String> fields = new LinkedHashSet();
        collectReferencedFields(node, fields, 0);
        return fields;
    }

    private static void collectReferencedFields(JsonNode node, Set<String> fields, int depth) {
        if (node == null || depth > MongoPipeLimits.FIELD_PATH_DEPTH) {
            return;
        }
        if (node.isTextual()) {
            String text = node.asText();
            if (text.startsWith("$$")) {
                return;
            }
            if (text.startsWith("$")) {
                String fieldPath = text.substring(1);
                if (fieldPath.length() > 0 && fieldPath.length() <= MongoPipeLimits.MAX_FIELD_PATH_CHARS) {
                    fields.add(fieldPath);
                }
            }
            return;
        }
        if (node.isArray()) {
            for (JsonNode item : node) {
                collectReferencedFields(item, fields, depth + 1);
            }
            return;
        }
        if (node.isObject()) {
            Iterator<String> names = node.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                collectReferencedFields(node.get(name), fields, depth + 1);
            }
        }
    }

    /**
     * 中文说明：解析后的 pipeline。
     * 包含所有 stage 列表与解析阶段产生的诊断（UNKNOWN_STAGE 等）。
     */
    public record ParsedPipeline(
            String pipelineId,
            List<ParsedStage> stages,
            List<MongoPipeApiResponse.Diagnostic> parseDiagnostics) {
    }

    /**
     * 中文说明：解析后的单个 stage。
     * 包含原始 JsonNode、元数据、截断标记、定义/引用字段集合。
     */
    public record ParsedStage(
            int index,
            String stageName,
            JsonNode rawValue,
            StageSupportTable.StageMeta meta,
            boolean truncated,
            Set<String> definedFields,
            Set<String> referencedFields) {
    }
}
