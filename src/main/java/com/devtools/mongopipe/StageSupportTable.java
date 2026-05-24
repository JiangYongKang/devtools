package com.devtools.mongopipe;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * MongoDB 聚合管道 Stage 支持表。
 * 版本锁定 STAGE_TABLE_VERSION，禁止运行时动态扩展。
 *
 * 与任务 183 NoSQL 排版的差异：
 * - 183 识别的是 JSON 运算符（$eq/$gt 等），作用于查询条件内部。
 * - 本任务识别的是 pipeline 顶层 stage（$match/$group 等），作用于管道阶段。
 * - 两表禁止跨包复写，命名空间独立。
 *
 * Stage 分类：
 * - 过滤类：$match
 * - 投影类：$project, $unset, $replaceRoot, $replaceWith
 * - 分组类：$group, $count
 * - 排序类：$sort, $sortByCount
 * - 分页类：$limit, $skip
 * - 展开类：$unwind
 * - 联查类：$lookup, $graphLookup
 * - 集合类：$unionWith
 * - 分面类：$facet, $bucket, $bucketAuto
 * - 其他：$addFields, $set, $out, $merge, $sample
 */
public final class StageSupportTable {

    private static final Map<String, StageMeta> SUPPORTED_STAGES;

    static {
        Map<String, StageMeta> m = new LinkedHashMap<>();

        m.put("$match", new StageMeta("$match", "过滤", Category.FILTER,
                Set.of("query"), false, Set.of()));

        m.put("$project", new StageMeta("$project", "投影", Category.PROJECTION,
                Set.of("specification"), false, Set.of()));

        m.put("$unset", new StageMeta("$unset", "移除字段", Category.PROJECTION,
                Set.of("fields"), false, Set.of()));

        m.put("$replaceRoot", new StageMeta("$replaceRoot", "替换根", Category.PROJECTION,
                Set.of("newRoot"), true, Set.of()));

        m.put("$replaceWith", new StageMeta("$replaceWith", "替换文档", Category.PROJECTION,
                Set.of("expression"), false, Set.of()));

        m.put("$group", new StageMeta("$group", "分组聚合", Category.GROUPING,
                Set.of("_id", "accumulators"), true, Set.of("_id")));

        m.put("$count", new StageMeta("$count", "计数", Category.GROUPING,
                Set.of("field"), false, Set.of()));

        m.put("$sort", new StageMeta("$sort", "排序", Category.SORTING,
                Set.of("sortKey"), true, Set.of()));

        m.put("$sortByCount", new StageMeta("$sortByCount", "分组计数排序", Category.SORTING,
                Set.of("expression"), true, Set.of()));

        m.put("$limit", new StageMeta("$limit", "限制条数", Category.PAGINATION,
                Set.of("n"), false, Set.of()));

        m.put("$skip", new StageMeta("$skip", "跳过条数", Category.PAGINATION,
                Set.of("n"), false, Set.of()));

        m.put("$unwind", new StageMeta("$unwind", "展开数组", Category.UNWIND,
                Set.of("path", "includeArrayIndex", "preserveNullAndEmptyArrays"),
                true, Set.of("path")));

        m.put("$lookup", new StageMeta("$lookup", "左外连接", Category.JOIN,
                Set.of("from", "localField", "foreignField", "as", "let", "pipeline"),
                true, Set.of("from", "as")));

        m.put("$graphLookup", new StageMeta("$graphLookup", "图递归连接", Category.JOIN,
                Set.of("from", "startWith", "connectFromField", "connectToField", "as",
                        "maxDepth", "depthField", "restrictSearchWithMatch"),
                true, Set.of("from", "as")));

        m.put("$unionWith", new StageMeta("$unionWith", "集合并集", Category.SET_OP,
                Set.of("coll", "pipeline"), true, Set.of("coll")));

        m.put("$facet", new StageMeta("$facet", "多面聚合", Category.FACET,
                Set.of("outputFields"), true, Set.of()));

        m.put("$bucket", new StageMeta("$bucket", "分桶", Category.FACET,
                Set.of("groupBy", "boundaries", "default", "output"),
                true, Set.of("groupBy", "boundaries")));

        m.put("$bucketAuto", new StageMeta("$bucketAuto", "自动分桶", Category.FACET,
                Set.of("groupBy", "buckets", "output", "granularity"),
                true, Set.of("groupBy", "buckets")));

        m.put("$addFields", new StageMeta("$addFields", "添加字段", Category.PROJECTION,
                Set.of("specification"), false, Set.of()));

        m.put("$set", new StageMeta("$set", "设置字段", Category.PROJECTION,
                Set.of("specification"), false, Set.of()));

        m.put("$out", new StageMeta("$out", "输出到集合", Category.OUTPUT,
                Set.of("collection"), false, Set.of("collection")));

        m.put("$merge", new StageMeta("$merge", "合并到集合", Category.OUTPUT,
                Set.of("into", "on", "whenMatched", "whenNotMatched"),
                true, Set.of("into")));

        m.put("$sample", new StageMeta("$sample", "随机采样", Category.OTHER,
                Set.of("size"), false, Set.of()));

        SUPPORTED_STAGES = Collections.unmodifiableMap(m);
    }

    private StageSupportTable() {
    }

    /**
     * 中文说明：检查 stage 名是否在支持表中。
     * 返回 null 表示未知 stage，由调用方生成 UNKNOWN_STAGE 警告。
     */
    public static StageMeta lookup(String stageName) {
        if (stageName == null) {
            return null;
        }
        return SUPPORTED_STAGES.get(stageName);
    }

    /**
     * 中文说明：获取所有支持的 stage 名集合，用于 DOC 生成。
     */
    public static Set<String> allStageNames() {
        return SUPPORTED_STAGES.keySet();
    }

    /**
     * 中文说明：Stage 元数据。
     * 包含名称、中文描述、分类、必填字段、是否复杂、摘要关注字段。
     */
    public record StageMeta(
            String name,
            String description,
            Category category,
            Set<String> knownFields,
            boolean complex,
            Set<String> summaryFields) {
    }

    /**
     * 中文说明：Stage 功能分类，用于顺序建议占位排序。
     * 推荐顺序：过滤→投影→展开→分组→排序→分页→联查→分面→输出。
     */
    public enum Category {
        FILTER(1, "过滤类"),
        PROJECTION(2, "投影类"),
        UNWIND(3, "展开类"),
        GROUPING(4, "分组类"),
        SORTING(5, "排序类"),
        PAGINATION(6, "分页类"),
        JOIN(7, "联查类"),
        SET_OP(8, "集合类"),
        FACET(9, "分面类"),
        OUTPUT(10, "输出类"),
        OTHER(99, "其他");

        private final int order;
        private final String label;

        Category(int order, String label) {
            this.order = order;
            this.label = label;
        }

        public int order() {
            return order;
        }

        public String label() {
            return label;
        }
    }
}
