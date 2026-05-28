package com.devtools.ugcreport;

/**
 * UGC 举报工单锁定上界与版本常量。
 * 所有数值由 DOC_280 声明为只读发布，禁止在运行时通过配置修改。
 * 与其他任务包的上界无复写关系。
 */
public final class UgcReportLimits {

    /** 中文说明：单工单最大证据条数；超过后创建阶段拒绝，不进入分类与 SLA 起算。 */
    public static final int MAX_EVIDENCE_PER_TICKET = 20;

    /** 中文说明：SLA 最大层级数；Tier1(基础)→Tier2(升级)→Tier3(最终升级)，共 3 级。 */
    public static final int MAX_SLA_TIERS = 3;

    /** 中文说明：单工单 witness 最大条数；超过按时间升序截断最早条目，保留最新。 */
    public static final int MAX_WITNESSES = 128;

    /** 中文说明：登记保留期（天），默认 365 天；过期后由清理任务归档。 */
    public static final int REGISTRATION_RETENTION_DAYS = 365;

    /** 中文说明：批量导入条数上界；超过直接返回 BATCH_SIZE_EXCEEDED。 */
    public static final int MAX_BATCH_ITEMS = 50;

    /** 中文说明：举报分类规则版本号，仅支持 V1，运行时不可变。 */
    public static final String CLASSIFY_VERSION = "ugc-report-classify-v1.0.0";

    /** 中文说明：下架状态机版本号，用于阶段迁移表审计对齐。 */
    public static final String TAKEDOWN_SM_VERSION = "ugc-takedown-sm-v1.0.0";

    /** 中文说明：SLA 档位规则版本号，用于 SLA 起算与升级链偏序审计对齐。 */
    public static final String SLA_RULE_VERSION = "ugc-sla-rule-v1.0.0";

    private UgcReportLimits() {
    }
}
