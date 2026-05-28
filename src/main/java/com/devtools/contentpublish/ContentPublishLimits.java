package com.devtools.contentpublish;

/**
 * 内容发布治理锁定上界与常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 * 与其他任务上界无复写关系，语义正交。
 */
public final class ContentPublishLimits {

    /** 中文说明：最大版本跨度；基线与目标版本间隔超过此值时拒绝 diff，最坏情况版本数上界。 */
    public static final int MAX_VERSION_SPAN = 100;

    /** 中文说明：单 diff 最大字节；超过时按字段优先级截断 diff 摘要，保留 witness。 */
    public static final int MAX_DIFF_BYTES = 65536;

    /** 中文说明：阻断 witness 最大条数；超过按严重级别降序 + 字段优先级升序截断最早条目。 */
    public static final int MAX_BLOCK_WITNESSES = 64;

    /** 中文说明：批量预检条数上界；超过直接返回 BATCH_SIZE_EXCEEDED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：登记保留策略版本标识，用于幂等键与快照版本绑定。 */
    public static final String RETENTION_POLICY = "publish-retention-v1.0.0";

    /** 中文说明：diff 规则版本号，运行时不可变，版本冲突时拒绝 diff。 */
    public static final String DIFF_RULE_VERSION = "content-diff-rule-v1.0.0";

    /** 中文说明：闸门规则版本号，用于发布闸门审计对齐。 */
    public static final String GATE_RULE_VERSION = "publish-gate-rule-v1.0.0";

    /** 中文说明：快照版本号，用于登记幂等键生成的确定性。 */
    public static final String SNAPSHOT_VERSION = "content-snapshot-v1.0.0";

    /** 中文说明：稿件标识最长字符数，用于输入校验。 */
    public static final int MAX_ARTICLE_ID_LEN = 128;

    /** 中文说明：版本标识最长字符数，用于输入校验。 */
    public static final int MAX_VERSION_ID_LEN = 64;

    /** 中文说明：幂等键最长字符数，用于登记幂等校验。 */
    public static final int MAX_IDEMPOTENCY_KEY_LEN = 128;

    /** 中文说明：可 diff 字段值最大长度；超过时字段 diff 截断标记。 */
    public static final int MAX_FIELD_VALUE_LEN = 4096;

    /** 中文说明：单稿件历史版本最坏情况上界；超过此值时登记阶段拒绝。 */
    public static final int MAX_HISTORY_VERSIONS = 500;

    /** 中文说明：阻断规则版本号，用于阻断规则冲突检测。 */
    public static final String BLOCK_RULE_VERSION = "block-rule-v1.0.0";

    private ContentPublishLimits() {
    }
}
