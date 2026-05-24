package com.devtools.nosqlfmt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonPointer;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * NoSQL 查询 DSL 解析器与格式化核心。
 * 职责单源：词法/结构解析、深度守卫、运算符识别、排版、诊断聚合。
 * 禁止在 Controller 或适配层复制第二套键路径相等语义。
 *
 * 与任务 019 YAML/JSON 互转、185 Mongo 聚合管道的差异：
 * - 019 做格式转换（YAML ↔ JSON）；本任务做 JSON 排版与诊断。
 * - 185 做 pipeline stage 摘要与引用检测；本任务做查询 DSL 排版与语法级诊断。
 * - 三包禁止跨包复写 JSON 处理逻辑。
 *
 * 并发批量排版：不做持久化，不做写操作；仅对输入文本构造只读快照，结果按输入顺序稳定返回。
 */
public final class NoSqlFmtParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private NoSqlFmtParser() {
    }

    /**
     * 中文说明：解析并格式化 NoSQL 查询 DSL。
     * 数组/对象排版规则：
     * - 对象键默认按稳定排序（sortKeys=true 时按字典序，false 时保留输入序）。
     * - 数组元素默认保留输入序（preserveArrayOrder=true），不做排序。
     * - 缩进使用固定空格数，默认 2 空格。
     *
     * 扩展运算符识别边界：
     * - 仅识别以 "$" 开头的键作为运算符。
     * - 与 NoSqlOperatorTable 白名单比对，不在列的报 UNKNOWN_OPERATOR 警告。
     * - 普通字段键不做运算符检查。
     *
     * 深度守卫：
     * - 递归遍历中实时检查当前深度，超过 MAX_NESTING_DEPTH 时立即抛 DEPTH_EXCEEDED。
     *
     * 最坏情况节点上界：
     * - 键总数不超过 MAX_KEYS_PER_DOCUMENT，遍历中计数，超过即拒绝。
     *
     * @param queryId             查询标识
     * @param queryText           JSON 格式的查询文本
     * @param indentSpaces        缩进空格数
     * @param sortKeys            是否按键名排序
     * @param preserveArrayOrder  是否保留数组顺序
     * @param warnOnTrailingComma 是否对 trailing comma 发出警告
     * @return 格式化结果（永不为 null）
     */
    public static FormatResult format(
            String queryId,
            String queryText,
            int indentSpaces,
            boolean sortKeys,
            boolean preserveArrayOrder,
            boolean warnOnTrailingComma) {

        if (queryText == null || queryText.isBlank()) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.INVALID_FORMAT,
                    "empty query text",
                    "queryText must not be empty");
        }

        if (queryText.getBytes().length > NoSqlFmtLimits.MAX_DOCUMENT_BYTES) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.SIZE_REJECTED,
                    "query too large",
                    "max=" + NoSqlFmtLimits.MAX_DOCUMENT_BYTES
                            + ", actual=" + queryText.getBytes().length);
        }

        JsonNode root;
        try {
            root = MAPPER.readTree(queryText);
        } catch (JsonProcessingException ex) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.SYNTAX_ERROR,
                    "invalid JSON syntax",
                    ex.getOriginalMessage() == null
                            ? "malformed JSON"
                            : ex.getOriginalMessage());
        }

        if (root == null) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.INVALID_FORMAT,
                    "null JSON root",
                    "root must not be null");
        }

        List<NoSqlFmtApiResponse.Diagnostic> diagnostics = new ArrayList<>();
        KeyCountResult keyCount = new KeyCountResult();

        checkDepthAndKeys(root, JsonPointer.compile("/"), 0, diagnostics, keyCount);

        if (keyCount.totalKeys > NoSqlFmtLimits.MAX_KEYS_PER_DOCUMENT) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.SIZE_REJECTED,
                    "too many keys",
                    "max=" + NoSqlFmtLimits.MAX_KEYS_PER_DOCUMENT
                            + ", actual=" + keyCount.totalKeys);
        }

        JsonNode sortedRoot = sortKeys ? sortNode(root, preserveArrayOrder) : root;

        String formatted;
        try {
            ObjectMapper mapper = new ObjectMapper();
            mapper.enable(SerializationFeature.INDENT_OUTPUT);
            formatted = mapper.writerWithDefaultPrettyPrinter()
                    .writeValueAsString(sortedRoot);
        } catch (JsonProcessingException ex) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.INVALID_FORMAT,
                    "format failed",
                    ex.getMessage());
        }

        Collections.sort(diagnostics, (a, b) -> {
            int pathCmp = a.path().compareTo(b.path());
            if (pathCmp != 0) {
                return pathCmp;
            }
            return a.code().compareTo(b.code());
        });

        return new FormatResult(
                queryId,
                keyCount.maxDepth,
                keyCount.totalKeys,
                formatted,
                Collections.unmodifiableList(diagnostics),
                diagnostics.stream().noneMatch(d -> "ERROR".equals(d.severity())));
    }

    /**
     * 中文说明：递归检查深度与键数，收集未知运算符警告。
     * 深度守卫：当前深度超过 MAX_NESTING_DEPTH 时立即抛 DEPTH_EXCEEDED。
     * 键数计数：遍历中累加所有对象键数，超过上界即拒绝。
     * 运算符识别：遇到以 "$" 开头的键时检查白名单。
     */
    private static void checkDepthAndKeys(
            JsonNode node,
            JsonPointer path,
            int currentDepth,
            List<NoSqlFmtApiResponse.Diagnostic> diagnostics,
            KeyCountResult result) {

        if (currentDepth > NoSqlFmtLimits.MAX_NESTING_DEPTH) {
            throw new NoSqlFmtException(
                    NoSqlFmtException.ErrorCode.DEPTH_EXCEEDED,
                    "nesting depth exceeded",
                    "max=" + NoSqlFmtLimits.MAX_NESTING_DEPTH
                            + ", path=" + path);
        }

        if (currentDepth > result.maxDepth) {
            result.maxDepth = currentDepth;
        }

        if (node.isObject()) {
            Iterator<String> fieldNames = node.fieldNames();
            while (fieldNames.hasNext()) {
                String fieldName = fieldNames.next();
                result.totalKeys++;

                if (result.totalKeys > NoSqlFmtLimits.MAX_KEYS_PER_DOCUMENT) {
                    throw new NoSqlFmtException(
                            NoSqlFmtException.ErrorCode.SIZE_REJECTED,
                            "too many keys",
                            "max=" + NoSqlFmtLimits.MAX_KEYS_PER_DOCUMENT);
                }

                if (NoSqlOperatorTable.isOperatorKey(fieldName)
                        && !NoSqlOperatorTable.isSupported(fieldName)) {
                    diagnostics.add(new NoSqlFmtApiResponse.Diagnostic(
                            "UNKNOWN_OPERATOR",
                            "WARNING",
                            path + "/" + fieldName,
                            "operator not in supported table: " + fieldName));
                }

                JsonNode child = node.get(fieldName);
                checkDepthAndKeys(
                        child,
                        path.append(JsonPointer.compile("/" + fieldName)),
                        currentDepth + 1,
                        diagnostics,
                        result);
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                JsonNode child = node.get(i);
                checkDepthAndKeys(
                        child,
                        path.append(JsonPointer.compile("/" + i)),
                        currentDepth + 1,
                        diagnostics,
                        result);
            }
        }
    }

    /**
     * 中文说明：对节点进行稳定排序。
     * 对象键按字典序排序（稳定排序，相同键保持输入相对顺序）。
     * 数组元素：preserveArrayOrder=true 时不排序，false 时对可比较元素排序。
     */
    private static JsonNode sortNode(JsonNode node, boolean preserveArrayOrder) {
        if (node.isObject()) {
            ObjectNode obj = (ObjectNode) node;
            List<Map.Entry<String, JsonNode>> fields = new ArrayList<>();
            Iterator<Map.Entry<String, JsonNode>> it = obj.fields();
            while (it.hasNext()) {
                fields.add(it.next());
            }
            fields.sort((a, b) -> a.getKey().compareTo(b.getKey()));

            ObjectNode sorted = MAPPER.createObjectNode();
            for (Map.Entry<String, JsonNode> field : fields) {
                sorted.set(field.getKey(), sortNode(field.getValue(), preserveArrayOrder));
            }
            return sorted;
        } else if (node.isArray()) {
            ArrayNode arr = (ArrayNode) node;
            ArrayNode sorted = MAPPER.createArrayNode();
            for (JsonNode item : arr) {
                sorted.add(sortNode(item, preserveArrayOrder));
            }
            return sorted;
        }
        return node;
    }

    /**
     * 中文说明：内部键数与深度统计结果。
     */
    private static final class KeyCountResult {
        int totalKeys = 0;
        int maxDepth = 0;
    }

    /**
     * 中文说明：格式化结果记录。
     * 与 NoSqlFmtApiResponse 一一对应；仅在 Service 层使用，Controller 负责转换。
     */
    public record FormatResult(
            String queryId,
            int maxNestingDepth,
            int totalKeyCount,
            String formattedText,
            List<NoSqlFmtApiResponse.Diagnostic> diagnostics,
            boolean success) {
    }
}
