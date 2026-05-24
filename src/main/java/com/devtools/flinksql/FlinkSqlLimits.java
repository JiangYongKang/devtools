package com.devtools.flinksql;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Flink SQL 窗口语义注释锁定上界与版本常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 * 与任务 018 SQL 排版、189 Spark SQL 的上界无复写关系：
 * - 018 侧重关键字大小写与缩进，无窗口语义识别。
 * - 189 侧重 CTE/子查询缩进与 Spark 方言，不处理 Flink 窗口函数。
 * - 本任务仅识别 GROUP WINDOW 与 OVER WINDOW，不跨包复写对方缩进规则。
 */
public final class FlinkSqlLimits {

    /** 中文说明：锁定支持的 Flink 版本子集；仅在文档中声明真实 Flink SQL Client 联调步骤。 */
    public static final String FLINK_VERSION = "Flink-1.17-window-subset";

    /** 中文说明：规则表版本号，用于发布闸门审计对齐；版本切换须在注释中写明。 */
    public static final String WINDOW_RULES_VERSION = "window-rules-v1.0.0";

    /** 中文说明：时间属性识别规则版本；proc/event time 识别边界由此版本控制。 */
    public static final String TIME_ATTRIBUTE_RULES_VERSION = "time-attribute-v1.0.0";

    /** 中文说明：单 SQL 片段最大字节数；超过后解析阶段拒绝，不进入窗口识别。 */
    public static final int MAX_SQL_BYTES = 65536;

    /** 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：单片段内最大窗口数上界；超过后截断并记录警告，避免 OOM。 */
    public static final int MAX_WINDOWS_PER_SQL = 64;

    /** 中文说明：支持的 GROUP WINDOW 函数集合（TUMBLE/HOP/SESSION/CUMULATE 占位）。 */
    public static final Set<String> SUPPORTED_GROUP_WINDOWS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("TUMBLE", "HOP", "SESSION", "CUMULATE")));

    /** 中文说明：支持的 OVER WINDOW 关键字集合；当前版本仅做占位标记不深入解析。 */
    public static final Set<String> OVER_WINDOW_KEYWORDS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("OVER", "PARTITION BY", "ORDER BY", "RANGE BETWEEN", "ROWS BETWEEN")));

    private FlinkSqlLimits() {
    }
}
