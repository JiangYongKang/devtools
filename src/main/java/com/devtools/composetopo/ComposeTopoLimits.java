package com.devtools.composetopo;

/**
 * Docker Compose YAML 服务依赖拓扑锁定上界与版本子集常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与其他任务的职责边界：
 * - 本任务专注 Compose YAML 静态依赖拓扑分析，不执行 docker compose up
 * - 与其他任务命名空间独立，禁止跨包复写字段与错误码含义
 */
public final class ComposeTopoLimits {

    /** 中文说明：单 Compose 文件最大服务数；超过后拒绝，避免图分析复杂度爆炸。 */
    public static final int MAX_SERVICES = 200;

    /** 中文说明：单 Compose YAML 文件最大字节数；超过直接拒绝，避免大内存占用。 */
    public static final int MAX_COMPOSE_BYTES = 1024 * 1024;

    /** 中文说明：批量请求文件数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：最大图遍历深度；用于环检测与分层序上界守卫。 */
    public static final int MAX_GRAPH_DEPTH = 500;

    /** 中文说明：是否解析 profiles 字段占位策略：true 表示记录但不参与依赖边计算。 */
    public static final boolean PARSE_PROFILES_PLACEHOLDER = true;

    /** 中文说明：external network 引用策略：记录为外部依赖占位，不参与拓扑排序。 */
    public static final String EXTERNAL_NETWORK_STRATEGY = "PLACEHOLDER_ONLY";

    /** 中文说明：Compose 版本子集，仅支持 Compose V2 3.x 与 V2 规范的交集。 */
    public static final String COMPOSE_SUBSET_VERSION = "compose-subset-v2-3.x";

    /** 中文说明：拓扑分析规则版本号，用于发布闸门审计对齐。 */
    public static final String TOPO_RULES_VERSION = "topo-rules-v1.0.0";

    private ComposeTopoLimits() {
    }
}
