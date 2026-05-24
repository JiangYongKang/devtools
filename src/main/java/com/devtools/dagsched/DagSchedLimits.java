package com.devtools.dagsched;

/**
 * DAG 调度治理常量配置。
 * 本任务仅基于文本依赖生成时间表占位，不提交或触发真实作业。
 *
 * 与其他任务的边界：
 * - 与任务 001 配置中心：本任务常量编译期固定，不读取运行时配置。
 * - 与任务 123 真实 Airflow 联调：本服务不连接调度器，仅做静态分析。
 *
 * 并发批量解析：仅对输入依赖文本构造只读快照，结果按输入顺序稳定返回。
 */
public final class DagSchedLimits {

    /** 依赖语法版本：task_a >> task_b 格式。 */
    public static final String DEP_SYNTAX_VERSION = "1";

    /** 拓扑分层算法版本：Kahn 算法，并列节点按字典序稳定排序。 */
    public static final String TOPO_VERSION = "1";

    /** 时间表占位版本：启发式时长估算，不保证与真实调度器执行时长一致。 */
    public static final String SCHEDULE_VERSION = "1";

    /** 最大节点数：单 DAG 最多 5000 节点，超过直接拒绝。 */
    public static final int MAX_NODES = 5000;

    /** 最大边数：单 DAG 最多 20000 条边，超过直接拒绝。 */
    public static final int MAX_EDGES = 20000;

    /** 批量条数上界：单次批量最多 32 个 DAG。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 单条依赖行最大字符数：超过则截断标记。 */
    public static final int MAX_LINE_CHARS = 500;

    /** 节点名称最大长度：超过则非法节点名称错误。 */
    public static final int MAX_NODE_NAME_LENGTH = 100;

    /** 默认节点时长占位值：调用方未注入时长时使用的默认分钟数。 */
    public static final int DEFAULT_DURATION_MINUTES = 5;

    /** 时长字段是否来自调用方注入：是，支持请求体中指定各节点时长。 */
    public static final boolean DURATION_FROM_CALLER = true;

    /** 并列稳定排序键：节点名称字典序，确保相同输入分层顺序确定。 */
    public static final String TIE_BREAKER_KEY = "nodeNameLexicographical";

    private DagSchedLimits() {
    }
}
