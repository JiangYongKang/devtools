package com.devtools.promrule;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * PromQL 函数支持表。
 * 版本号 FUNCTION_TABLE_VERSION 锁定，用于发布闸门审计对齐，禁止在运行时动态修改。
 *
 * 函数分类：
 * - AGGREGATION：sum/min/max/avg/count 等聚合函数，含 by/without 子句
 * - RATE：rate/increase/irate 等区间向量函数，含时间窗口参数
 * - TRANSFORM：label_replace/label_join 等 label 操作函数
 * - PREDICATE：absent/ceil/floor 等数学谓词函数
 * - AGGREGATION_OVER_TIME：sum_over_time/min_over_time 等时序聚合
 * - QUANTILE：quantile/quantile_over_time 分位数函数
 *
 * 静态解析 disclaimer：本服务仅做表达式文本静态分析，不连接 Prometheus 做实时 series 采样。
 * 未在本表中的函数标记为 UNSUPPORTED_SYNTAX（WARNING 级别），不静默忽略。
 */
public final class PromFunctionTable {

    public enum FunctionCategory {
        AGGREGATION("聚合函数", "含 by/without 子句，按维度分组计算"),
        RATE("区间速率", "rate/increase/irate 等，需时间窗口参数"),
        TRANSFORM("Label 变换", "label_replace/label_join 等 label 操作"),
        PREDICATE("数学谓词", "abs/ceil/floor/absent 等"),
        AGGREGATION_OVER_TIME("时序聚合", "_over_time 后缀函数"),
        QUANTILE("分位数", "quantile 相关函数"),
        BINARY("二元操作", "算术/比较运算符"),
        SUBQUERY("子查询", "嵌套表达式带时间范围");

        private final String label;
        private final String description;

        FunctionCategory(String label, String description) {
            this.label = label;
            this.description = description;
        }

        public String label() {
            return label;
        }

        public String description() {
            return description;
        }
    }

    public record FunctionMeta(
            String name,
            FunctionCategory category,
            String summaryTemplate,
            boolean hasTimeWindow,
            boolean supportsByWithout) {
    }

    private static final Map<String, FunctionMeta> FUNCTIONS;

    static {
        Map<String, FunctionMeta> m = new HashMap<>();

        // 聚合函数
        m.put("sum", new FunctionMeta("sum", FunctionCategory.AGGREGATION,
                "对所有样本值求和", false, true));
        m.put("min", new FunctionMeta("min", FunctionCategory.AGGREGATION,
                "取所有样本值的最小值", false, true));
        m.put("max", new FunctionMeta("max", FunctionCategory.AGGREGATION,
                "取所有样本值的最大值", false, true));
        m.put("avg", new FunctionMeta("avg", FunctionCategory.AGGREGATION,
                "计算所有样本值的平均值", false, true));
        m.put("count", new FunctionMeta("count", FunctionCategory.AGGREGATION,
                "统计时间序列数量", false, true));
        m.put("stddev", new FunctionMeta("stddev", FunctionCategory.AGGREGATION,
                "计算样本值的标准差", false, true));
        m.put("stdvar", new FunctionMeta("stdvar", FunctionCategory.AGGREGATION,
                "计算样本值的方差", false, true));
        m.put("topk", new FunctionMeta("topk", FunctionCategory.AGGREGATION,
                "取前 K 个最大的样本值", false, true));
        m.put("bottomk", new FunctionMeta("bottomk", FunctionCategory.AGGREGATION,
                "取前 K 个最小的样本值", false, true));
        m.put("count_values", new FunctionMeta("count_values", FunctionCategory.AGGREGATION,
                "按样本值分组计数", false, true));
        m.put("quantile", new FunctionMeta("quantile", FunctionCategory.QUANTILE,
                "计算分布的 φ-分位数", false, true));

        // 区间速率函数
        m.put("rate", new FunctionMeta("rate", FunctionCategory.RATE,
                "计算区间向量的平均每秒增长率", true, false));
        m.put("increase", new FunctionMeta("increase", FunctionCategory.RATE,
                "计算区间向量的增长量", true, false));
        m.put("irate", new FunctionMeta("irate", FunctionCategory.RATE,
                "基于最后两个点计算瞬时增长率", true, false));
        m.put("idelta", new FunctionMeta("idelta", FunctionCategory.RATE,
                "基于最后两个点计算差值", true, false));
        m.put("delta", new FunctionMeta("delta", FunctionCategory.RATE,
                "计算区间向量首尾的差值", true, false));

        // 时序聚合函数
        m.put("sum_over_time", new FunctionMeta("sum_over_time", FunctionCategory.AGGREGATION_OVER_TIME,
                "区间内所有样本值求和", true, false));
        m.put("min_over_time", new FunctionMeta("min_over_time", FunctionCategory.AGGREGATION_OVER_TIME,
                "区间内所有样本值的最小值", true, false));
        m.put("max_over_time", new FunctionMeta("max_over_time", FunctionCategory.AGGREGATION_OVER_TIME,
                "区间内所有样本值的最大值", true, false));
        m.put("avg_over_time", new FunctionMeta("avg_over_time", FunctionCategory.AGGREGATION_OVER_TIME,
                "区间内所有样本值的平均值", true, false));
        m.put("count_over_time", new FunctionMeta("count_over_time", FunctionCategory.AGGREGATION_OVER_TIME,
                "区间内所有样本点计数", true, false));
        m.put("stddev_over_time", new FunctionMeta("stddev_over_time", FunctionCategory.AGGREGATION_OVER_TIME,
                "区间内样本值的标准差", true, false));
        m.put("stdvar_over_time", new FunctionMeta("stdvar_over_time", FunctionCategory.AGGREGATION_OVER_TIME,
                "区间内样本值的方差", true, false));
        m.put("quantile_over_time", new FunctionMeta("quantile_over_time", FunctionCategory.QUANTILE,
                "区间内样本值的 φ-分位数", true, false));

        // Label 变换函数
        m.put("label_replace", new FunctionMeta("label_replace", FunctionCategory.TRANSFORM,
                "正则替换标签值", false, false));
        m.put("label_join", new FunctionMeta("label_join", FunctionCategory.TRANSFORM,
                "连接多个标签值", false, false));

        // 数学谓词函数
        m.put("abs", new FunctionMeta("abs", FunctionCategory.PREDICATE,
                "取绝对值", false, false));
        m.put("ceil", new FunctionMeta("ceil", FunctionCategory.PREDICATE,
                "向上取整", false, false));
        m.put("floor", new FunctionMeta("floor", FunctionCategory.PREDICATE,
                "向下取整", false, false));
        m.put("round", new FunctionMeta("round", FunctionCategory.PREDICATE,
                "四舍五入", false, false));
        m.put("exp", new FunctionMeta("exp", FunctionCategory.PREDICATE,
                "自然指数", false, false));
        m.put("ln", new FunctionMeta("ln", FunctionCategory.PREDICATE,
                "自然对数", false, false));
        m.put("log2", new FunctionMeta("log2", FunctionCategory.PREDICATE,
                "以 2 为底的对数", false, false));
        m.put("log10", new FunctionMeta("log10", FunctionCategory.PREDICATE,
                "以 10 为底的对数", false, false));
        m.put("sqrt", new FunctionMeta("sqrt", FunctionCategory.PREDICATE,
                "平方根", false, false));
        m.put("absent", new FunctionMeta("absent", FunctionCategory.PREDICATE,
                "检测时间序列是否不存在", false, false));
        m.put("clamp", new FunctionMeta("clamp", FunctionCategory.PREDICATE,
                "将值限制在 min 和 max 之间", false, false));
        m.put("clamp_min", new FunctionMeta("clamp_min", FunctionCategory.PREDICATE,
                "将值限制不小于 min", false, false));
        m.put("clamp_max", new FunctionMeta("clamp_max", FunctionCategory.PREDICATE,
                "将值限制不大于 max", false, false));

        FUNCTIONS = Collections.unmodifiableMap(m);
    }

    /**
     * 中文说明：查找函数元数据。
     * 返回 null 表示函数不在支持表中，调用方应记录 UNSUPPORTED_SYNTAX 警告。
     * 禁止对未知函数静默忽略，必须在 diagnostics 中体现。
     */
    public static FunctionMeta lookup(String functionName) {
        if (functionName == null) {
            return null;
        }
        return FUNCTIONS.get(functionName.toLowerCase());
    }

    /**
     * 中文说明：获取所有支持的函数名集合。
     * 用于 DOC 函数表生成与单测断言。
     */
    public static Set<String> allFunctionNames() {
        return FUNCTIONS.keySet();
    }

    private PromFunctionTable() {
    }
}
