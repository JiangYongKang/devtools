package com.devtools.helmvalues;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

/**
 * Helm Values 合并核心解析器。
 * 职责单源：YAML 解析、深度 merge、冲突检测、diff 摘要、统计聚合，
 * 禁止在 Controller 或 Service 层复制第二套键路径相等语义。
 *
 * 与 Helm 官方 merge 差异：
 * - 禁止静默类型 coerce，类型不匹配时产生 TYPE_CONFLICT witness
 * - 空 overlay 返回显式 EMPTY_OVERLAY 空态码，不静默返回 base
 * - 支持多种数组合并策略，不限于 Helm 默认的 REPLACE
 * - 提供深度守卫与键数上界，避免恶意输入导致 DoS
 *
 * 并发语义：本类所有方法为纯函数，输入只读，无状态，线程安全。
 * 并发批量 merge 为乐观无锁，每个请求独立解析，无版本冲突问题。
 */
public final class HelmValuesParser {

    private static final ObjectMapper YAML_MAPPER = new ObjectMapper(new YAMLFactory());
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE_REF =
            new TypeReference<LinkedHashMap<String, Object>>() {};

    private HelmValuesParser() {
    }

    /**
     * 中文说明：合并选项。
     * 包含数组合并策略、类型冲突是否阻断、是否仅返回 diff。
     */
    public record MergeOptions(
            HelmValuesLimits.ArrayMergeStrategy arrayMergeStrategy,
            boolean failOnTypeConflict,
            boolean returnDiffOnly
    ) {
    }

    /**
     * 中文说明：合并上下文。
     * 承载合并过程中的冲突 witness、diff hunk、截断路径等中间状态。
     */
    public static class MergeContext {
        final List<HelmValuesApiResponse.ConflictWitness> conflictWitnesses = new ArrayList<>();
        final List<HelmValuesApiResponse.DiffHunk> diffHunks = new ArrayList<>();
        final List<String> truncatedPaths = new ArrayList<>();
        int baseKeyCount = 0;
        int overlayKeyCount = 0;
        int mergedKeyCount = 0;
        int maxDepth = 0;
        int arrayMergeCount = 0;
        int conflictCount = 0;

        public void addConflictWitness(String type, String keyPath, String baseType, String overlayType, String message) {
            conflictWitnesses.add(new HelmValuesApiResponse.ConflictWitness(type, keyPath, baseType, overlayType, message));
            conflictCount++;
        }

        public void addDiffHunk(String keyPath, String operation, String oldValue, String newValue, String arrayChangeType) {
            diffHunks.add(new HelmValuesApiResponse.DiffHunk(keyPath, operation, oldValue, newValue, arrayChangeType));
        }

        public void addTruncatedPath(String path) {
            truncatedPaths.add(path);
        }
    }

    /**
     * 中文说明：合并结果。
     * 包含合并后的 YAML 字符串、合并上下文、空态码。
     */
    public record MergeResult(
            String mergedYaml,
            MergeContext context,
            String emptyOverlayCode,
            boolean success
    ) {
    }

    /**
     * 中文说明：执行 values 合并。
     * 数组 merge 策略：见 HelmValuesLimits.ArrayMergeStrategy 枚举说明。
     * null 覆盖语义：overlay 的 null 值会覆盖 base 的非 null 值（Helm 行为一致）。
     * 深度守卫：超过 MAX_NESTING_DEPTH 时截断并记录 witness。
     * 最坏情况键数上界：单文件 MAX_KEY_COUNT，解析前检查字节数，解析中累计键数。
     *
     * @param mergeId 合并标识
     * @param baseYaml base values YAML 字符串
     * @param overlayYaml overlay values YAML 字符串
     * @param options 合并选项
     * @return 合并结果
     */
    public static MergeResult merge(String mergeId, String baseYaml, String overlayYaml, MergeOptions options) {
        if (overlayYaml == null || overlayYaml.trim().isEmpty()) {
            MergeContext ctx = new MergeContext();
            return new MergeResult(baseYaml, ctx, HelmValuesLimits.EMPTY_OVERLAY_CODE, true);
        }

        checkSizeLimits(baseYaml, overlayYaml);

        JsonNode baseNode = parseYaml(baseYaml, "base");
        JsonNode overlayNode = parseYaml(overlayYaml, "overlay");

        MergeContext ctx = new MergeContext();

        countKeys(baseNode, 0, ctx, "base");
        countKeys(overlayNode, 0, ctx, "overlay");

        if (ctx.baseKeyCount > HelmValuesLimits.MAX_KEY_COUNT) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.KEY_COUNT_EXCEEDED,
                    "base key count exceeded",
                    "max=" + HelmValuesLimits.MAX_KEY_COUNT + ", actual=" + ctx.baseKeyCount
            );
        }
        if (ctx.overlayKeyCount > HelmValuesLimits.MAX_KEY_COUNT) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.KEY_COUNT_EXCEEDED,
                    "overlay key count exceeded",
                    "max=" + HelmValuesLimits.MAX_KEY_COUNT + ", actual=" + ctx.overlayKeyCount
            );
        }

        JsonNode mergedNode = deepMerge(baseNode, overlayNode, "", 0, ctx, options);

        String mergedYaml = toYamlString(mergedNode);

        ctx.mergedKeyCount = countKeys(mergedNode, 0, new MergeContext(), "merged");

        return new MergeResult(mergedYaml, ctx, null, true);
    }

    /**
     * 中文说明：检查字节数上界。
     * 超过 MAX_VALUES_BYTES 直接拒绝，避免大内存占用。
     */
    private static void checkSizeLimits(String baseYaml, String overlayYaml) {
        if (baseYaml != null && baseYaml.getBytes().length > HelmValuesLimits.MAX_VALUES_BYTES) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.SIZE_REJECTED,
                    "base values too large",
                    "max=" + HelmValuesLimits.MAX_VALUES_BYTES + ", actual=" + baseYaml.getBytes().length
            );
        }
        if (overlayYaml != null && overlayYaml.getBytes().length > HelmValuesLimits.MAX_VALUES_BYTES) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.SIZE_REJECTED,
                    "overlay values too large",
                    "max=" + HelmValuesLimits.MAX_VALUES_BYTES + ", actual=" + overlayYaml.getBytes().length
            );
        }
    }

    /**
     * 中文说明：解析 YAML 字符串为 JsonNode。
     * 解析失败抛出 INVALID_YAML，禁止静默 best-effort 修复。
     */
    private static JsonNode parseYaml(String yaml, String source) {
        if (yaml == null || yaml.trim().isEmpty()) {
            return JSON_MAPPER.createObjectNode();
        }
        try {
            return YAML_MAPPER.readTree(yaml);
        } catch (IOException ex) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.INVALID_YAML,
                    source + " values is invalid YAML",
                    ex.getMessage()
            );
        }
    }

    /**
     * 中文说明：统计键数与最大深度。
     * 用于键数上界检查与统计信息输出。
     * 仅在顶层调用时更新 ctx 中的计数，避免递归重复累加。
     */
    private static int countKeys(JsonNode node, int depth, MergeContext ctx, String source) {
        if (node == null || node.isNull()) {
            return 0;
        }
        if (depth > ctx.maxDepth) {
            ctx.maxDepth = depth;
        }
        if (node.isObject()) {
            int count = 0;
            var it = node.fields();
            while (it.hasNext()) {
                var entry = it.next();
                count++;
                count += countKeys(entry.getValue(), depth + 1, ctx, null);
            }
            if ("base".equals(source)) {
                ctx.baseKeyCount = count;
            } else if ("overlay".equals(source)) {
                ctx.overlayKeyCount = count;
            }
            return count;
        }
        if (node.isArray()) {
            int count = 0;
            for (int i = 0; i < node.size(); i++) {
                count += countKeys(node.get(i), depth + 1, ctx, null);
            }
            return count;
        }
        return 0;
    }

    /**
     * 中文说明：深度合并两个 JsonNode。
     * 核心合并逻辑：
     * - 两个都是 Object：递归合并每个字段
     * - 两个都是 Array：根据 arrayMergeStrategy 执行
     * - 类型不同：记录 TYPE_CONFLICT witness，failOnTypeConflict=true 时抛出
     * - overlay 为 null：覆盖 base 值
     *
     * 深度守卫：depth >= MAX_NESTING_DEPTH 时截断，返回 TRUNCATION_MARKER。
     */
    private static JsonNode deepMerge(JsonNode base, JsonNode overlay, String path, int depth, MergeContext ctx, MergeOptions options) {
        if (depth >= HelmValuesLimits.MAX_NESTING_DEPTH) {
            ctx.addTruncatedPath(path);
            ctx.addConflictWitness("DEPTH_TRUNCATED", path, null, null, "depth exceeded max nesting depth");
            return JSON_MAPPER.getNodeFactory().textNode(HelmValuesLimits.TRUNCATION_MARKER);
        }

        if (overlay == null || overlay.isNull()) {
            if (base != null && !base.isNull()) {
                ctx.addDiffHunk(path, "MODIFY", valueToString(base), "null", null);
            }
            return overlay;
        }

        if (base == null || base.isNull()) {
            ctx.addDiffHunk(path, "ADD", null, valueToString(overlay), null);
            return overlay.deepCopy();
        }

        if (base.isObject() && overlay.isObject()) {
            return mergeObjects((ObjectNode) base, (ObjectNode) overlay, path, depth, ctx, options);
        }

        if (base.isArray() && overlay.isArray()) {
            return mergeArrays((ArrayNode) base, (ArrayNode) overlay, path, ctx, options);
        }

        if (base.getNodeType() != overlay.getNodeType()) {
            String baseType = base.getNodeType().name();
            String overlayType = overlay.getNodeType().name();
            String message = String.format("type conflict at %s: base=%s, overlay=%s", path, baseType, overlayType);

            if (options.failOnTypeConflict()) {
                throw new HelmValuesException(
                        HelmValuesException.ErrorCode.TYPE_CONFLICT,
                        "type conflict detected",
                        message,
                        path
                );
            }

            ctx.addConflictWitness("TYPE_CONFLICT", path, baseType, overlayType, message);
            ctx.addDiffHunk(path, "MODIFY", valueToString(base), valueToString(overlay), null);
            return overlay.deepCopy();
        }

        if (!base.equals(overlay)) {
            ctx.addDiffHunk(path, "MODIFY", valueToString(base), valueToString(overlay), null);
        }
        return overlay.deepCopy();
    }

    /**
     * 中文说明：合并两个 ObjectNode。
     * 遍历 overlay 的所有字段，对每个字段递归执行 deepMerge。
     */
    private static ObjectNode mergeObjects(ObjectNode base, ObjectNode overlay, String path, int depth, MergeContext ctx, MergeOptions options) {
        ObjectNode result = JSON_MAPPER.createObjectNode();

        Set<String> allKeys = new HashSet<>();
        var baseIt = base.fields();
        while (baseIt.hasNext()) {
            allKeys.add(baseIt.next().getKey());
        }
        var overlayIt = overlay.fields();
        while (overlayIt.hasNext()) {
            allKeys.add(overlayIt.next().getKey());
        }

        for (String key : allKeys) {
            String newPath = path.isEmpty() ? key : path + "." + key;
            JsonNode baseVal = base.get(key);
            boolean hasOverlayKey = overlay.has(key);
            JsonNode overlayVal = overlay.get(key);

            if (!hasOverlayKey) {
                if (baseVal != null) {
                    result.set(key, baseVal.deepCopy());
                }
            } else {
                result.set(key, deepMerge(baseVal, overlayVal, newPath, depth + 1, ctx, options));
            }
        }

        return result;
    }

    /**
     * 中文说明：合并两个 ArrayNode。
     * 根据 arrayMergeStrategy 执行不同策略：
     * - REPLACE：overlay 完全替换 base（Helm 默认）
     * - MERGE_APPEND：overlay 追加到 base 尾部
     * - MERGE_PREPEND：overlay 插入到 base 头部
     * - MERGE_DEDUP：合并后去重（基于 toString 比较）
     */
    private static ArrayNode mergeArrays(ArrayNode base, ArrayNode overlay, String path, MergeContext ctx, MergeOptions options) {
        ctx.arrayMergeCount++;
        ArrayNode result = JSON_MAPPER.createArrayNode();

        switch (options.arrayMergeStrategy()) {
            case REPLACE -> {
                result.addAll(overlay.deepCopy());
                ctx.addDiffHunk(path, "ARRAY_CHANGE",
                        "[" + base.size() + " items]", "[" + overlay.size() + " items]", "REPLACE");
            }
            case MERGE_APPEND -> {
                result.addAll(base.deepCopy());
                result.addAll(overlay.deepCopy());
                ctx.addDiffHunk(path, "ARRAY_CHANGE",
                        "[" + base.size() + " items]", "[" + result.size() + " items]", "APPEND");
            }
            case MERGE_PREPEND -> {
                result.addAll(overlay.deepCopy());
                result.addAll(base.deepCopy());
                ctx.addDiffHunk(path, "ARRAY_CHANGE",
                        "[" + base.size() + " items]", "[" + result.size() + " items]", "PREPEND");
            }
            case MERGE_DEDUP -> {
                Set<String> seen = new HashSet<>();
                for (JsonNode item : base) {
                    String key = item.toString();
                    if (seen.add(key)) {
                        result.add(item.deepCopy());
                    }
                }
                for (JsonNode item : overlay) {
                    String key = item.toString();
                    if (seen.add(key)) {
                        result.add(item.deepCopy());
                    }
                }
                ctx.addDiffHunk(path, "ARRAY_CHANGE",
                        "[" + base.size() + " items]", "[" + result.size() + " items]", "DEDUP");
            }
        }

        return result;
    }

    /**
     * 中文说明：将 JsonNode 转换为值字符串用于 diff 显示。
     * 简单值直接输出，复杂值输出类型标记。
     */
    private static String valueToString(JsonNode node) {
        if (node == null || node.isNull()) {
            return "null";
        }
        if (node.isTextual()) {
            return node.asText();
        }
        if (node.isNumber()) {
            return node.asText();
        }
        if (node.isBoolean()) {
            return node.asText();
        }
        if (node.isObject()) {
            return "[object]";
        }
        if (node.isArray()) {
            return "[" + node.size() + " items]";
        }
        return node.toString();
    }

    /**
     * 中文说明：将 JsonNode 转换为 YAML 字符串。
     */
    private static String toYamlString(JsonNode node) {
        try {
            Map<String, Object> map = YAML_MAPPER.convertValue(node, MAP_TYPE_REF);
            return YAML_MAPPER.writeValueAsString(map);
        } catch (Exception ex) {
            throw new HelmValuesException(
                    HelmValuesException.ErrorCode.INVALID_YAML,
                    "failed to serialize merged values",
                    ex.getMessage()
            );
        }
    }

    /**
     * 中文说明：将合并结果转换为 API 响应。
     * 用于 Service 层从 MergeContext 构造 HelmValuesApiResponse。
     */
    public static HelmValuesApiResponse toApiResponse(String mergeId, MergeResult mergeResult, int baseBytes, int overlayBytes) {
        MergeContext ctx = mergeResult.context();
        int mergedBytes = mergeResult.mergedYaml() != null ? mergeResult.mergedYaml().getBytes().length : 0;

        HelmValuesApiResponse.MergeStats stats = new HelmValuesApiResponse.MergeStats(
                ctx.baseKeyCount,
                ctx.overlayKeyCount,
                ctx.mergedKeyCount,
                ctx.maxDepth,
                ctx.conflictCount,
                ctx.arrayMergeCount,
                baseBytes,
                overlayBytes,
                mergedBytes
        );

        return new HelmValuesApiResponse(
                mergeId,
                HelmValuesLimits.MERGE_RULES_VERSION,
                mergeResult.mergedYaml(),
                Collections.unmodifiableList(ctx.conflictWitnesses),
                Collections.unmodifiableList(ctx.diffHunks),
                stats,
                mergeResult.emptyOverlayCode(),
                Collections.unmodifiableList(ctx.truncatedPaths),
                mergeResult.success()
        );
    }
}
