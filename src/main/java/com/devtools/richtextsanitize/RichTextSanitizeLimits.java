package com.devtools.richtextsanitize;

/**
 * 富文本消毒锁定上界与策略版本常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 * 与其他任务包的上界无复写关系：
 * - 本任务单文档最大字节 64KB；嵌套深度上界 16；witness 最大条数 64。
 * - 批量校验条数上界 16；策略版本保留为 latest + 前 2 个历史快照。
 */
public final class RichTextSanitizeLimits {

    /** 中文说明：单文档最大字节数；超过后截断并记录 witness，避免 OOM。 */
    public static final int MAX_DOCUMENT_BYTES = 65536;

    /** 中文说明：DOM 嵌套深度上界；超过后从超限节点开始剥离，记录 witness。 */
    public static final int MAX_NESTING_DEPTH = 16;

    /** 中文说明：单条文档剥离 witness 最大条数；超过后仅保留前 64 条，末尾追加截断标记。 */
    public static final int MAX_WITNESS_COUNT = 64;

    /** 中文说明：批量校验请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 16;

    /** 中文说明：消毒后摘要占位最大长度；超出部分省略为 ... */
    public static final int MAX_SUMMARY_LENGTH = 200;

    /** 中文说明：最坏情况标签数上界（每 10 字节约 1 个标签名，保守估计）。 */
    public static final int WORST_CASE_TAG_COUNT = MAX_DOCUMENT_BYTES / 10;

    /** 中文说明：策略版本号，用于调用方契约对齐与安全审计闸门。 */
    public static final String POLICY_VERSION = "richtext-policy-v1.0.0";

    /** 中文说明：白名单表版本号，用于发布时标签子集变更追踪。 */
    public static final String WHITELIST_VERSION = "whitelist-table-v1.0.0";

    /** 中文说明：URL 协议占位白名单；仅允许 http/https/mailto 协议。 */
    public static final String[] ALLOWED_URL_SCHEMES = {"http:", "https:", "mailto:"};

    private RichTextSanitizeLimits() {
    }
}
