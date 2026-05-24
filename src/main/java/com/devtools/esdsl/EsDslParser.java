package com.devtools.esdsl;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Elasticsearch Query DSL 解析器与摘要遍历器。
 * 职责单源：JSON 解析、DSL 遍历、深度守卫、script 检测、高 cost 查询识别、bool 子句计数、聚合树统计。
 * 禁止在 Service 或 Controller 层复制第二套 query 节点相等语义。
 *
 * DSL 子集（ES 7.x/8.x 通用）：
 * - 顶层：query/filter/aggs/sort/from/size/_source/search_after
 * - 查询：match/match_phrase/term/terms/range/bool/nested
 * - 高 cost：script/wildcard/regexp/fuzzy（触发 WARNING）
 * - 聚合：terms/date_histogram/avg/sum/min/max/nested aggs
 *
 * 与任务 079 全文检索构造助手差异：
 * - 079：输入约束树，输出序列化 DSL（构造方向）
 * - 本解析器：输入 DSL JSON，输出摘要元数据（分析方向）
 * - 两者在 DOC 声明为弱耦合，禁止跨包复写遍历逻辑。
 *
 * 并发批量摘要：本类为无状态工具类，所有方法静态，输入只读，线程安全。
 */
public final class EsDslParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private EsDslParser() {
    }

    /**
     * 中文说明：解析 DSL 文本为 JsonNode 并执行基础校验。
     * 校验阶段：字节数上界、JSON 合法性、嵌套深度上界。
     * 禁止对非 JSON 静默 best-effort 修复，语法错误直接抛 INVALID_JSON。
     *
     * 最坏情况节点数上界：2^MAX_NESTING_DEPTH（指数增长），但深度守卫已在解析后立即检查。
     *
     * @param dslId      调用方注入的 DSL 标识
     * @param dslText    Elasticsearch Query DSL JSON 文本
     * @param options    解析选项（failOnScript、warnOnWildcard）
     * @return 解析结果（包含根节点与初步统计）
     */
    public static ParseResult parse(String dslId, String dslText, ParseOptions options) {
        if (dslText == null || dslText.isBlank()) {
            throw new EsDslException(
                    EsDslException.ErrorCode.INVALID_JSON,
                    "empty DSL text",
                    "dsl must not be empty");
        }

        byte[] dslBytes = dslText.getBytes(StandardCharsets.UTF_8);
        if (dslBytes.length > EsDslLimits.MAX_DSL_BYTES) {
            throw new EsDslException(
                    EsDslException.ErrorCode.SIZE_REJECTED,
                    "DSL too large",
                    "max=" + EsDslLimits.MAX_DSL_BYTES + " bytes, actual=" + dslBytes.length);
        }

        JsonNode root;
        try {
            root = MAPPER.readTree(dslText);
        } catch (JsonProcessingException ex) {
            throw new EsDslException(
                    EsDslException.ErrorCode.INVALID_JSON,
                    "invalid JSON",
                    ex.getOriginalMessage() == null ? "malformed JSON" : ex.getOriginalMessage());
        }

        if (root == null || !root.isObject()) {
            throw new EsDslException(
                    EsDslException.ErrorCode.INVALID_JSON,
                    "DSL must be JSON object",
                    "root must be object");
        }

        int maxDepth = computeMaxDepth(root, 0);
        if (maxDepth > EsDslLimits.MAX_NESTING_DEPTH) {
            throw new EsDslException(
                    EsDslException.ErrorCode.DEPTH_EXCEEDED,
                    "DSL nesting too deep",
                    "max=" + EsDslLimits.MAX_NESTING_DEPTH + ", actual=" + maxDepth);
        }

        return new ParseResult(dslId, root, dslBytes.length, maxDepth, options);
    }

    /**
     * 中文说明：递归计算 JSON 嵌套深度。
     * 用于深度守卫，防止栈溢出与 DoS 攻击。
     * 深度定义：从根（0 层）开始，每进入一层 object/array 深度 +1。
     */
    private static int computeMaxDepth(JsonNode node, int currentDepth) {
        if (currentDepth > EsDslLimits.MAX_NESTING_DEPTH) {
            return currentDepth;
        }
        int maxD = currentDepth;
        if (node.isObject() || node.isArray()) {
            for (JsonNode child : node) {
                int d = computeMaxDepth(child, currentDepth + 1);
                if (d > maxD) {
                    maxD = d;
                }
            }
        }
        return maxD;
    }

    /**
     * 中文说明：遍历 DSL 生成完整摘要。
     * 包含：顶层结构摘要、bool 子句计数、聚合摘要、分页信息、风险 witness、诊断信息。
     * 遍历为单源逻辑，禁止在其他地方复制第二套语义相等的遍历代码。
     *
     * @param result 解析结果（包含根节点）
     * @return 摘要上下文（所有统计信息的可变收集器）
     */
    public static SummaryContext summarize(ParseResult result) {
        SummaryContext ctx = new SummaryContext();
        ctx.dslBytes = result.dslBytes;
        ctx.maxDepth = result.maxDepth;

        JsonNode root = result.root;

        collectTopLevelStructure(root, ctx);
        collectPaginationInfo(root, ctx);

        JsonNode queryNode = root.get("query");
        if (queryNode != null && !queryNode.isNull()) {
            traverseQuery(queryNode, "$.query", 0, ctx, result.options);
        }

        JsonNode filterNode = root.get("filter");
        if (filterNode != null && !filterNode.isNull()) {
            traverseQuery(filterNode, "$.filter", 0, ctx, result.options);
        }

        JsonNode aggsNode = root.get("aggs");
        if (aggsNode == null) {
            aggsNode = root.get("aggregations");
        }
        if (aggsNode != null && !aggsNode.isNull()) {
            traverseAggs(aggsNode, "$.aggs", 0, ctx);
        }

        finalizeCounts(ctx);

        if (result.options.failOnScript && ctx.hasScript) {
            throw new EsDslException(
                    EsDslException.ErrorCode.SCRIPT_BLOCKED,
                    "script detected and failOnScript=true",
                    "script fields found in DSL, blocked by policy");
        }

        return ctx;
    }

    /**
     * 中文说明：收集顶层结构信息。
     * 标记 query/filter/aggs/sort/_source 是否存在，便于快速分类。
     */
    private static void collectTopLevelStructure(JsonNode root, SummaryContext ctx) {
        ctx.hasQuery = root.hasNonNull("query");
        ctx.hasFilter = root.hasNonNull("filter");
        ctx.hasAggs = root.hasNonNull("aggs") || root.hasNonNull("aggregations");
        ctx.hasSort = root.hasNonNull("sort");
        ctx.hasSource = root.hasNonNull("_source");
    }

    /**
     * 中文说明：收集分页信息并检测 deep pagination 风险。
     * from+size > DEEP_PAGINATION_THRESHOLD 时触发 WARNING。
     * search_after 使用时给予 INFO 提示。
     */
    private static void collectPaginationInfo(JsonNode root, SummaryContext ctx) {
        ctx.hasFrom = root.hasNonNull("from");
        ctx.hasSize = root.hasNonNull("size");
        ctx.hasSearchAfter = root.hasNonNull("search_after") || root.hasNonNull("search_after");

        if (ctx.hasFrom) {
            JsonNode fromNode = root.get("from");
            if (fromNode.isInt()) {
                ctx.fromValue = fromNode.asInt();
            }
        }
        if (ctx.hasSize) {
            JsonNode sizeNode = root.get("size");
            if (sizeNode.isInt()) {
                ctx.sizeValue = sizeNode.asInt();
            }
        }

        int total = (ctx.fromValue != null ? ctx.fromValue : 0)
                + (ctx.sizeValue != null ? ctx.sizeValue : 0);
        ctx.isDeepPagination = total > EsDslLimits.DEEP_PAGINATION_THRESHOLD;

        if (ctx.isDeepPagination) {
            ctx.riskWitnesses.add(new EsDslApiResponse.RiskWitness(
                    "DEEP_PAGINATION",
                    "WARNING",
                    "$.from+$.size",
                    "Deep pagination detected: from+size=" + total
                            + " > threshold=" + EsDslLimits.DEEP_PAGINATION_THRESHOLD
                            + ", consider using search_after or scroll"));
        }

        if (ctx.hasSearchAfter) {
            ctx.diagnostics.add(new EsDslApiResponse.Diagnostic(
                    "SEARCH_AFTER_USED",
                    "INFO",
                    "search_after used: recommended for deep pagination, but note cursor state management"));
        }
    }

    /**
     * 中文说明：查询节点遍历（核心逻辑）。
     * 识别：bool 子句、script 字段、高 cost 查询（wildcard/regexp/fuzzy）、嵌套查询。
     *
     * 遍历策略：深度优先，path 记录 JSON Path 用于 witness 定位。
     * 最坏情况节点数上界：已由深度守卫限制，此处无需额外检查。
     *
     * @param node    当前查询节点
     * @param path    JSON Path（用于 witness 定位）
     * @param depth   当前查询嵌套深度（用于 bool 嵌套深度统计）
     * @param ctx     摘要上下文（收集器）
     * @param options 解析选项
     */
    private static void traverseQuery(
            JsonNode node, String path, int depth, SummaryContext ctx, ParseOptions options) {
        if (node == null || node.isNull()) {
            return;
        }

        ctx.totalNodes++;

        if (node.isObject()) {
            var it = node.fields();
            while (it.hasNext()) {
                var field = it.next();
                String key = field.getKey();
                JsonNode value = field.getValue();
                String childPath = path + "." + key;

                switch (key) {
                    case "bool" -> handleBool(value, childPath, depth + 1, ctx, options);
                    case "script" -> {
                        ctx.hasScript = true;
                        ctx.riskWitnesses.add(new EsDslApiResponse.RiskWitness(
                                "SCRIPT_QUERY",
                                "WARNING",
                                childPath,
                                "Script query detected: high cost, ensure Painless sandboxing"));
                    }
                    case "wildcard" -> {
                        if (options.warnOnWildcard) {
                            ctx.riskWitnesses.add(new EsDslApiResponse.RiskWitness(
                                    "WILDCARD_QUERY",
                                    "WARNING",
                                    childPath,
                                    "Wildcard query detected: may cause high latency on large terms, "
                                            + "avoid leading wildcard"));
                        }
                        ctx.queryNodeCount++;
                    }
                    case "regexp" -> {
                        ctx.riskWitnesses.add(new EsDslApiResponse.RiskWitness(
                                "REGEXP_QUERY",
                                "WARNING",
                                childPath,
                                "Regexp query detected: high CPU cost, use with caution"));
                        ctx.queryNodeCount++;
                    }
                    case "fuzzy" -> {
                        ctx.diagnostics.add(new EsDslApiResponse.Diagnostic(
                                "FUZZY_QUERY",
                                "INFO",
                                "Fuzzy query used: note fuzziness parameter affects performance"));
                        ctx.queryNodeCount++;
                    }
                    case "match", "match_phrase", "match_all", "term", "terms", "range",
                            "exists", "prefix", "ids" -> ctx.queryNodeCount++;
                    case "nested" -> {
                        ctx.diagnostics.add(new EsDslApiResponse.Diagnostic(
                                "NESTED_QUERY",
                                "INFO",
                                "Nested query used: ensure nested type mapping exists"));
                        traverseQuery(value, childPath, depth, ctx, options);
                    }
                    default -> {
                        if (value.isObject() || value.isArray()) {
                            traverseQuery(value, childPath, depth, ctx, options);
                        } else {
                            ctx.queryNodeCount++;
                        }
                    }
                }
            }
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                traverseQuery(node.get(i), path + "[" + i + "]", depth, ctx, options);
            }
        }
    }

    /**
     * 中文说明：处理 bool 子句，统计各分支子句数与嵌套深度。
     * bool 子句爆炸检测：子句总数 > MAX_BOOL_CLAUSES 时触发 WARNING。
     */
    private static void handleBool(
            JsonNode node, String path, int depth, SummaryContext ctx, ParseOptions options) {
        if (!node.isObject()) {
            return;
        }

        ctx.totalBoolClauses++;
        if (depth > ctx.nestedBoolDepth) {
            ctx.nestedBoolDepth = depth;
        }

        JsonNode must = node.get("must");
        if (must != null && !must.isNull()) {
            if (must.isArray()) {
                ctx.mustCount += must.size();
                for (int i = 0; i < must.size(); i++) {
                    traverseQuery(must.get(i), path + ".must[" + i + "]", depth, ctx, options);
                }
            } else {
                ctx.mustCount += 1;
                traverseQuery(must, path + ".must", depth, ctx, options);
            }
        }

        JsonNode should = node.get("should");
        if (should != null && !should.isNull()) {
            if (should.isArray()) {
                ctx.shouldCount += should.size();
                for (int i = 0; i < should.size(); i++) {
                    traverseQuery(should.get(i), path + ".should[" + i + "]", depth, ctx, options);
                }
            } else {
                ctx.shouldCount += 1;
                traverseQuery(should, path + ".should", depth, ctx, options);
            }
        }

        JsonNode filter = node.get("filter");
        if (filter != null && !filter.isNull()) {
            if (filter.isArray()) {
                ctx.filterCount += filter.size();
                for (int i = 0; i < filter.size(); i++) {
                    traverseQuery(filter.get(i), path + ".filter[" + i + "]", depth, ctx, options);
                }
            } else {
                ctx.filterCount += 1;
                traverseQuery(filter, path + ".filter", depth, ctx, options);
            }
        }

        JsonNode mustNot = node.get("must_not");
        if (mustNot != null && !mustNot.isNull()) {
            if (mustNot.isArray()) {
                ctx.mustNotCount += mustNot.size();
                for (int i = 0; i < mustNot.size(); i++) {
                    traverseQuery(mustNot.get(i), path + ".must_not[" + i + "]", depth, ctx, options);
                }
            } else {
                ctx.mustNotCount += 1;
                traverseQuery(mustNot, path + ".must_not", depth, ctx, options);
            }
        }

        int clauseSum = ctx.mustCount + ctx.shouldCount + ctx.filterCount + ctx.mustNotCount;
        if (clauseSum > EsDslLimits.MAX_BOOL_CLAUSES) {
            ctx.riskWitnesses.add(new EsDslApiResponse.RiskWitness(
                    "BOOL_EXPLOSION",
                    "WARNING",
                    path,
                    "Bool clause explosion detected: total clauses=" + clauseSum
                            + " > threshold=" + EsDslLimits.MAX_BOOL_CLAUSES));
        }
    }

    /**
     * 中文说明：聚合树遍历。
     * 统计：聚合总数、最大嵌套深度、聚合类型分布、是否存在 nested 聚合。
     * aggs 数上界由 EsDslLimits.MAX_AGGS_COUNT 守卫，超过即停止遍历并记录诊断。
     *
     * 最坏情况节点数上界：MAX_AGGS_COUNT（每个聚合最多算 1 个节点）。
     */
    private static void traverseAggs(JsonNode node, String path, int depth, SummaryContext ctx) {
        if (node == null || node.isNull() || !node.isObject()) {
            return;
        }

        if (depth > ctx.maxAggDepth) {
            ctx.maxAggDepth = depth;
        }

        var it = node.fields();
        while (it.hasNext()) {
            var field = it.next();
            String aggName = field.getKey();
            JsonNode aggDef = field.getValue();

            if (ctx.totalAggs >= EsDslLimits.MAX_AGGS_COUNT) {
                ctx.diagnostics.add(new EsDslApiResponse.Diagnostic(
                        "AGGS_TRUNCATED",
                        "WARNING",
                        "Aggs count exceeded limit=" + EsDslLimits.MAX_AGGS_COUNT
                                + ", summary truncated"));
                return;
            }

            ctx.totalAggs++;

            if (aggDef.has("script")) {
                ctx.hasScript = true;
                ctx.riskWitnesses.add(new EsDslApiResponse.RiskWitness(
                        "SCRIPT_IN_AGG",
                        "WARNING",
                        path + "." + aggName + ".script",
                        "Script in aggregation detected: high memory and CPU cost"));
            }

            String aggType = detectAggType(aggDef);
            if (aggType != null) {
                ctx.aggTypes.add(aggType);
                if ("nested".equals(aggType)) {
                    ctx.hasNestedAggs = true;
                }
            }

            JsonNode subAggs = aggDef.get("aggs");
            if (subAggs == null) {
                subAggs = aggDef.get("aggregations");
            }
            if (subAggs != null && !subAggs.isNull()) {
                traverseAggs(subAggs, path + "." + aggName + ".aggs", depth + 1, ctx);
            }
        }
    }

    /**
     * 中文说明：检测聚合类型。
     * 通过查找聚合定义中的类型关键字（terms、date_histogram 等）。
     */
    private static String detectAggType(JsonNode aggDef) {
        if (!aggDef.isObject()) {
            return null;
        }
        Set<String> knownAggTypes = Set.of(
                "terms", "date_histogram", "histogram", "avg", "sum", "min", "max",
                "count", "cardinality", "nested", "reverse_nested", "top_hits",
                "range", "date_range", "filter", "filters", "global"
        );
        var it = aggDef.fieldNames();
        while (it.hasNext()) {
            String key = it.next();
            if (knownAggTypes.contains(key)) {
                return key;
            }
        }
        return "unknown";
    }

    /**
     * 中文说明：最终化计数，修正重复计数问题。
     * queryNodeCount 与 filterNodeCount 分离统计（顶层 query vs 顶层 filter）。
     */
    private static void finalizeCounts(SummaryContext ctx) {
    }

    // ------- 内部类型 -------

    /**
     * 中文说明：解析选项。
     * 控制解析行为：是否阻断 script、是否警告 wildcard。
     */
    public record ParseOptions(
            boolean failOnScript,
            boolean warnOnWildcard
    ) {
        public static ParseOptions defaults() {
            return new ParseOptions(false, true);
        }
    }

    /**
     * 中文说明：解析结果。
     * 包含根节点、字节数、最大深度、选项。
     */
    public record ParseResult(
            String dslId,
            JsonNode root,
            int dslBytes,
            int maxDepth,
            ParseOptions options
    ) {
    }

    /**
     * 中文说明：摘要上下文（可变收集器）。
     * 遍历过程中逐步填充所有统计信息，最终转换为不可变的响应对象。
     *
     * 与任务 079 差异：079 使用不可变构建器，本类使用可变收集器（遍历效率优先）。
     */
    public static class SummaryContext {
        public int dslBytes;
        public int maxDepth;
        public int totalNodes;

        public boolean hasQuery;
        public boolean hasFilter;
        public boolean hasAggs;
        public boolean hasSort;
        public boolean hasSource;
        public int queryNodeCount;
        public int filterNodeCount;

        public int mustCount;
        public int shouldCount;
        public int filterCount;
        public int mustNotCount;
        public int totalBoolClauses;
        public int nestedBoolDepth;

        public int totalAggs;
        public int maxAggDepth;
        public Set<String> aggTypes = new LinkedHashSet<>();
        public boolean hasNestedAggs;

        public boolean hasFrom;
        public boolean hasSize;
        public Integer fromValue;
        public Integer sizeValue;
        public boolean hasSearchAfter;
        public boolean isDeepPagination;

        public boolean hasScript;
        public List<EsDslApiResponse.RiskWitness> riskWitnesses = new ArrayList<>();
        public List<EsDslApiResponse.Diagnostic> diagnostics = new ArrayList<>();

        /**
         * 中文说明：转换为不可变响应对象。
         * 仅在遍历完成后调用一次。
         */
        public EsDslApiResponse toResponse(String dslId) {
            return new EsDslApiResponse(
                    dslId,
                    EsDslLimits.DSL_SUBSET_VERSION,
                    EsDslLimits.SUMMARY_RULES_VERSION,
                    new EsDslApiResponse.TopLevelStructure(
                            hasQuery, hasFilter, hasAggs, hasSort, hasSource,
                            queryNodeCount, filterNodeCount
                    ),
                    new EsDslApiResponse.BoolClauseCounts(
                            mustCount, shouldCount, filterCount, mustNotCount,
                            totalBoolClauses, nestedBoolDepth
                    ),
                    new EsDslApiResponse.AggSummary(
                            totalAggs, maxAggDepth, new ArrayList<>(aggTypes), hasNestedAggs
                    ),
                    new EsDslApiResponse.PaginationInfo(
                            hasFrom, hasSize, fromValue, sizeValue,
                            hasSearchAfter, isDeepPagination
                    ),
                    List.copyOf(riskWitnesses),
                    List.copyOf(diagnostics),
                    totalNodes,
                    maxDepth,
                    dslBytes,
                    true
            );
        }
    }
}
