package com.devtools.grafanadash;

/**
 * Grafana Dashboard 校验锁定上界与 schema 子集常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与其他任务的职责差异：
 * - Prometheus 任务：专注 PromQL 语法解析与执行计划
 * - 本任务：专注 Grafana dashboard JSON 的 templating 变量审计与 query 草稿校验
 * - 两者在 DOC 声明为弱耦合，禁止跨包复写变量名相等语义与错误码含义。
 *
 * 并发批量校验：只读 schema 快照，不做持久化，不做写操作，线程安全。
 */
public final class GrafanaDashboardLimits {

    /** 中文说明：单 dashboard 最大 templating 变量数；超过返回 SIZE_REJECTED。 */
    public static final int MAX_VARIABLES = 64;

    /** 中文说明：单 panel query 最大字节数；超过截断并记录 WARNING，返回截断摘要。 */
    public static final int MAX_QUERY_BYTES = 8192;

    /** 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：单 dashboard 最大 panel 数；用于防恶意 dashboard 爆炸。 */
    public static final int MAX_PANELS = 128;

    /** 中文说明：单 dashboard JSON 最大字节数；超过直接拒绝，避免大内存占用。 */
    public static final int MAX_DASHBOARD_BYTES = 262144;

    /** 中文说明：JSON 最大嵌套深度；超过拒绝，避免栈递归与 DoS。 */
    public static final int MAX_NESTING_DEPTH = 32;

    /** 中文说明：Grafana dashboard schema 子集版本号，锁定 Grafana 9.x/10.x 通用字段。 */
    public static final String DASHBOARD_SCHEMA_VERSION = "grafana-dash-v9.5-subset";

    /** 中文说明：校验规则版本号，用于 CI 发布闸门审计对齐。 */
    public static final String VALIDATION_RULES_VERSION = "validation-rules-v1.0.0";

    /** 中文说明：datasource 占位标记，用于识别未绑定 datasource 的 query。 */
    public static final String DATASOURCE_PLACEHOLDER = "${datasource}";

    /** 中文说明：query 语法占位标记前缀，用于识别 query 草稿中的变量占位。 */
    public static final String QUERY_VAR_PREFIX = "$";

    /** 中文说明：内置变量前缀，$__ 开头的变量为 Grafana 内置变量。 */
    public static final String BUILTIN_VAR_PREFIX = "$__";

    private GrafanaDashboardLimits() {
    }
}
