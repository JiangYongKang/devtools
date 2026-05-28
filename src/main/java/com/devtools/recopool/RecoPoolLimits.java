package com.devtools.recopool;

/**
 * 推荐池曝光计数锁定上界与规则版本常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 * Redis 键空间与 TTL 由本类常量承载，生产集群联调参数写在 DOC。
 */
public final class RecoPoolLimits {

    /** 中文说明：单池最大内容数；超过后池淘汰策略触发，新增内容需置换旧内容。 */
    public static final int MAX_POOL_SIZE = 10000;

    /** 中文说明：单用户窗口曝光上界；窗口内累计超过此值后阻断并返回超上限 witness。 */
    public static final int MAX_EXPOSURE_PER_WINDOW = 100;

    /** 中文说明：去重键最大字节数；超过后视为键非法，拒绝处理。 */
    public static final int MAX_DEDUP_KEY_BYTES = 512;

    /** 中文说明：Redis 曝光窗口 TTL（秒）；窗口过期后计数重置。 */
    public static final int EXPOSURE_WINDOW_TTL_SECONDS = 86400;

    /** 中文说明：批量预检条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：规则版本号；请求与服务版本不一致时返回 VERSION_MISMATCH。 */
    public static final String RULE_VERSION = "recopool-rule-v1.0.0";

    /** 中文说明：Redis 键前缀；用于命名空间隔离，避免与其他任务冲突。 */
    public static final String REDIS_KEY_PREFIX = "recopool:";

    /** 中文说明：Redis 曝光计数字段前缀；与去重键拼接形成最终键。 */
    public static final String REDIS_EXPOSURE_PREFIX = "exp:";

    /** 中文说明：Redis 池成员字段前缀；用于维护推荐池内容集合。 */
    public static final String REDIS_POOL_PREFIX = "pool:";

    /** 中文说明：witness 最大截断长度；超上限说明文本超过此长度后截断，防止响应体过大。 */
    public static final int MAX_WITNESS_MESSAGE_LENGTH = 256;

    private RecoPoolLimits() {
    }
}
