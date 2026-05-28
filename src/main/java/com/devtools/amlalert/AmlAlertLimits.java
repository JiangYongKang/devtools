package com.devtools.amlalert;

/**
 * 反洗钱大额交易识别锁定上界与阈值常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 * 与其他任务上界无复写关系，语义正交。
 */
public final class AmlAlertLimits {

    /** 中文说明：单批次最大扫描交易数；超过后批量阶段拒绝，不进入阈值判定。默认假设日交易扫描可达千万级。 */
    public static final int MAX_BATCH_SCAN = 1000;

    /** 中文说明：单交易最大关联字段数；超过后按字段优先级截断，保留 witness。 */
    public static final int MAX_FIELDS_PER_TRANSACTION = 32;

    /** 中文说明：草案保留期（天）；超过后标记为过期，禁止重复登记。 */
    public static final int DRAFT_RETENTION_DAYS = 180;

    /** 中文说明：重复 witness 最大条数；超过按阈值级别降序 + 时间升序截断最早条目。 */
    public static final int MAX_DUPLICATE_WITNESSES = 64;

    /** 中文说明：批量登记条数上界；超过直接返回 BATCH_SIZE_EXCEEDED。 */
    public static final int MAX_BATCH_REGISTER = 100;

    /** 中文说明：大额交易阈值规则版本号，运行时不可变，版本冲突时拒绝扫描。 */
    public static final String THRESHOLD_RULE_VERSION = "aml-threshold-rule-v1.0.0";

    /** 中文说明：标记算法版本号，用于监管报送审计对齐。 */
    public static final String MARKING_ALGORITHM_VERSION = "aml-marking-algorithm-v1.0.0";

    /** 中文说明：交易标识最长字符数，用于输入校验。 */
    public static final int MAX_TRANSACTION_ID_LEN = 64;

    /** 中文说明：币种代码最长字符数，用于输入校验（ISO 4217）。 */
    public static final int MAX_CURRENCY_LEN = 3;

    /** 中文说明：标记类型最长字符数，用于输入校验。 */
    public static final int MAX_MARKING_TYPE_LEN = 32;

    /** 中文说明：币种折算占位汇率，用于非人民币交易折算比较（1 人民币 = 1 基准单位）。 */
    public static final double CURRENCY_CONVERSION_RATE_PLACEHOLDER = 1.0;

    /** 中文说明：大额交易人民币阈值（单日累计），达到即触发标记。 */
    public static final double LARGE_TRANSACTION_THRESHOLD_CNY = 500000.0;

    /** 中文说明：大额交易外币阈值（单日累计，折算后比较），达到即触发标记。 */
    public static final double LARGE_TRANSACTION_THRESHOLD_FOREIGN = 100000.0;

    /** 中文说明：幂等键组成字段最大长度，用于重复检测键计算。 */
    public static final int MAX_IDEMPOTENCY_KEY_LEN = 128;

    private AmlAlertLimits() {
    }
}
