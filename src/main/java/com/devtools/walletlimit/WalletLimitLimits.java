package com.devtools.walletlimit;

/**
 * 钱包限额频控锁定上界与阈值常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 * 与其他任务上界无复写关系，语义正交。
 */
public final class WalletLimitLimits {

    /** 中文说明：单账户最大并行限额类型数；超过后评估阶段拒绝，不进入窗口计数。默认假设单账户最多同时受 8 类限额约束。 */
    public static final int MAX_LIMIT_TYPES_PER_ACCOUNT = 8;

    /** 中文说明：滑动窗口最大长度（秒）；窗口长度固定，不支持动态调整。默认最长 24 小时窗口。 */
    public static final int MAX_WINDOW_SECONDS = 86400;

    /** 中文说明：冻结 TTL 最大值（秒）；超过此值的冻结请求拒绝。默认最长冻结 7 天。 */
    public static final int MAX_FREEZE_TTL_SECONDS = 604800;

    /** 中文说明：单评估最大 witness 条数；超过按时间降序截断最早条目。 */
    public static final int MAX_WITNESSES = 64;

    /** 中文说明：批量评估条数上界；超过直接返回 BATCH_SIZE_EXCEEDED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：限额规则版本号，运行时不可变，版本冲突时拒绝评估。 */
    public static final String LIMIT_RULE_VERSION = "wallet-limit-rule-v1.0.0";

    /** 中文说明：评估算法版本号，用于风控审计与发布闸门对齐。 */
    public static final String EVALUATION_ALGORITHM_VERSION = "limit-evaluation-v1.0.0";

    /** 中文说明：账户标识最长字符数，用于输入校验。禁止复述真实钱包或银行卡标识字面。 */
    public static final int MAX_ACCOUNT_ID_LEN = 64;

    /** 中文说明：操作类型最长字符数，用于输入校验。 */
    public static final int MAX_OPERATION_TYPE_LEN = 32;

    /** 中文说明：维度标识最长字符数，用于输入校验。 */
    public static final int MAX_DIMENSION_LEN = 64;

    /** 中文说明：默认滑动窗口（秒），充值/提现/转账占位使用。 */
    public static final int DEFAULT_WINDOW_SECONDS = 3600;

    /** 中文说明：默认冻结 TTL（秒），超限后自动冻结时长占位。 */
    public static final int DEFAULT_FREEZE_TTL_SECONDS = 1800;

    /** 中文说明：充值默认次数限额，占位实现。 */
    public static final long DEFAULT_DEPOSIT_COUNT_LIMIT = 100;

    /** 中文说明：充值默认金额限额（分），占位实现。 */
    public static final long DEFAULT_DEPOSIT_AMOUNT_LIMIT = 1000000;

    /** 中文说明：提现默认次数限额，占位实现。 */
    public static final long DEFAULT_WITHDRAW_COUNT_LIMIT = 50;

    /** 中文说明：提现默认金额限额（分），占位实现。 */
    public static final long DEFAULT_WITHDRAW_AMOUNT_LIMIT = 500000;

    /** 中文说明：转账默认次数限额，占位实现。 */
    public static final long DEFAULT_TRANSFER_COUNT_LIMIT = 200;

    /** 中文说明：转账默认金额限额（分），占位实现。 */
    public static final long DEFAULT_TRANSFER_AMOUNT_LIMIT = 2000000;

    /** 中文说明：可信度字段取值范围：[0.0, 1.0]，1.0 表示完全可信。 */
    public static final double CREDIBILITY_FULL = 1.0;

    /** 中文说明：评估失败降级时可信度，用于区分「未超限」与「评估失败降级」。 */
    public static final double CREDIBILITY_DEGRADED = 0.0;

    private WalletLimitLimits() {
    }
}
