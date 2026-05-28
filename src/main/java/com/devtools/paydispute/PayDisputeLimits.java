package com.devtools.paydispute;

/**
 * 支付争议举证材料打包锁定上界与常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与其他任务包的上界无复写关系：
 * - 本任务专注支付争议举证材料打包，语义与其他任务正交。
 * - 材料类型子集、打包版本与哈希占位规则由本文档锁定，运行时不可变。
 */
public final class PayDisputeLimits {

    /** 中文说明：单争议最大材料数；超过后打包请求直接拒绝，最坏情况材料数上界。 */
    public static final int MAX_MATERIALS_PER_DISPUTE = 64;

    /** 中文说明：单材料最大元数据字节（估算）；超过后拒绝加入打包清单。 */
    public static final int MAX_MATERIAL_METADATA_BYTES = 4096;

    /** 中文说明：缺口 witness 最大条数；超过按材料类型升序截断最早条目。 */
    public static final int MAX_GAP_WITNESSES = 32;

    /** 中文说明：索引保留策略版本标识；用于发布闸门审计对齐。 */
    public static final String INDEX_RETENTION_POLICY = "index-retention-v1.0.0";

    /** 中文说明：批量打包条数上界；超过直接返回 BATCH_SIZE_EXCEEDED。 */
    public static final int MAX_BATCH_ITEMS = 16;

    /** 中文说明：打包规则版本号，运行时不可变，用于版本绑定与冲突检测。 */
    public static final String PACKAGE_RULE_VERSION = "pay-dispute-package-v1.0.0";

    /** 中文说明：索引版本号，用于索引键生成的确定性与版本对齐。 */
    public static final String INDEX_VERSION = "dispute-index-v1.0.0";

    /** 中文说明：哈希算法标识，用于材料哈希占位（SHA-256）。 */
    public static final String HASH_ALGORITHM = "SHA-256";

    /** 中文说明：材料元数据字段最大长度，用于字段截断与校验。 */
    public static final int MAX_MATERIAL_FIELD_LEN = 256;

    /** 中文说明：争议标识最大长度。 */
    public static final int MAX_DISPUTE_ID_LEN = 128;

    /** 中文说明：材料类型最大长度（枚举名长度）。 */
    public static final int MAX_MATERIAL_TYPE_LEN = 64;

    /** 中文说明：幂等键最大长度，用于打包幂等键的唯一性约束。 */
    public static final int MAX_IDEMPOTENCY_KEY_LEN = 128;

    /** 中文说明：批次标识最大长度。 */
    public static final int MAX_BATCH_ID_LEN = 128;

    /** 中文说明：索引保留天数，默认 3 年合规留存。 */
    public static final int INDEX_RETENTION_DAYS = 1095;

    private PayDisputeLimits() {
    }
}
