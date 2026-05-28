package com.devtools.installmentplan;

/**
 * 分期计划锁定上界与规则子集常量。
 * 所有数值由 DOC_271 声明为只读发布，禁止在运行时通过配置修改。
 * 与其他任务包（payvoucher/abacpolicy）的上界无复写关系。
 *
 * 最坏情况期次数上界：MAX_PERIODS=60，对应消费金融 5 年期按月分期。
 * 单计划最大字节：MAX_PLAN_BYTES=65536，覆盖 60 期明细序列化后的上界。
 * 差额 witness 保留条数：MAX_DISCREPANCY_WITNESSES=64，超出按期次升序截断。
 * 账期表版本保留策略：MAX_VERSION_RETENTION=10，同一订单保留最近 10 个版本。
 * 批量生成条数上界：MAX_BATCH_ITEMS=32。
 * 利率上限语义：MAX_ANNUAL_RATE=0.24（24% 年化），超出即违规，不按单利/复利区分。
 * 占位精度：AMOUNT_SCALE=2，所有金额按分位四舍五入。
 * 提前结清占位：PREPAYMENT_PLACEHOLDER="PREPAYMENT_PLACEHOLDER"，在注释与 DOC 一致。
 */
public final class InstallmentPlanLimits {

    public static final int MAX_PERIODS = 60;

    public static final int MAX_PLAN_BYTES = 65536;

    public static final int MAX_DISCREPANCY_WITNESSES = 64;

    public static final int MAX_VERSION_RETENTION = 10;

    public static final int MAX_BATCH_ITEMS = 32;

    public static final String MAX_ANNUAL_RATE = "0.24";

    public static final int AMOUNT_SCALE = 2;

    public static final String PLAN_RULE_VERSION = "installment-plan-rule-v1.0.0";

    public static final String ACCOUNT_PERIOD_VERSION = "account-period-v1.0.0";

    public static final String PREPAYMENT_PLACEHOLDER = "PREPAYMENT_PLACEHOLDER";

    public static final int MAX_ORDER_ID_LEN = 128;

    public static final int MAX_IDEMPOTENCY_KEY_LEN = 128;

    private InstallmentPlanLimits() {
    }
}
