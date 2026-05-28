package com.devtools.payhealthprobe;

/**
 * 支付渠道健康探针锁定上界与档位阈值常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 * 与其他任务上界无复写关系，语义正交。
 */
public final class PayHealthProbeLimits {

    /** 中文说明：最大渠道数；超过后聚合阶段拒绝，不进入档位判定。默认假设监控渠道可达数十。 */
    public static final int MAX_CHANNELS = 64;

    /** 中文说明：单渠道最大探针数；超过后按探针类型优先级截断，保留 witness。 */
    public static final int MAX_PROBES_PER_CHANNEL = 16;

    /** 中文说明：聚合窗口（分钟）；窗口样本不足时返回 completionRatio 指示完成度。 */
    public static final int AGGREGATION_WINDOW_MINUTES = 5;

    /** 中文说明：单窗口最小样本数；低于此值时标记为窗口不足，healthLevel 标记为 INDETERMINATE。 */
    public static final int MIN_SAMPLES_PER_WINDOW = 10;

    /** 中文说明：失效 witness 最大条数；超过按严重级别降序 + 时间升序截断最早条目。 */
    public static final int MAX_WITNESSES = 64;

    /** 中文说明：批量拉取条数上界；超过直接返回 BATCH_SIZE_EXCEEDED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：健康规则版本号，运行时不可变，版本冲突时拒绝聚合。 */
    public static final String HEALTH_RULE_VERSION = "pay-health-rule-v1.0.0";

    /** 中文说明：聚合算法版本号，用于发布闸门审计对齐。 */
    public static final String AGGREGATION_ALGORITHM_VERSION = "aggregation-algorithm-v1.0.0";

    /** 中文说明：渠道标识最长字符数，用于输入校验。 */
    public static final int MAX_CHANNEL_ID_LEN = 64;

    /** 中文说明：探针类型最长字符数，用于输入校验。 */
    public static final int MAX_PROBE_TYPE_LEN = 32;

    /** 中文说明：降级建议最长字符数，占位使用。 */
    public static final int MAX_DEGRADATION_SUGGESTION_LEN = 256;

    private PayHealthProbeLimits() {
    }
}
