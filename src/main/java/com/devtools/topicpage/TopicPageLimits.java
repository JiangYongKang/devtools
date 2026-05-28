package com.devtools.topicpage;

/**
 * 专题页面编排锁定上界与规则版本常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 * 与其他任务上界无复写关系，本任务命名空间独立。
 */
public final class TopicPageLimits {

    /** 中文说明：单专题最大组件数；超过后解析阶段拒绝，不进入环检测。最坏情况组件上界。 */
    public static final int MAX_COMPONENTS_PER_TOPIC = 500;

    /** 中文说明：单专题最大依赖边数；超过后解析阶段拒绝。最坏情况边数上界。 */
    public static final int MAX_DEPENDENCY_EDGES = 2000;

    /** 中文说明：草稿 JSON 最大字节数；超过后拒绝保存或按此截断（由调用方控制）。 */
    public static final int MAX_DRAFT_BYTES = 1024 * 1024;

    /** 中文说明：witness 最大条数；超过按组件 id 升序截断最早条目。 */
    public static final int MAX_WITNESS_COUNT = 128;

    /** 中文说明：批量预检条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：组件 id 最长字符数；用于校验与索引。 */
    public static final int MAX_COMPONENT_ID_LENGTH = 128;

    /** 中文说明：编排规则版本号，用于发布闸门审计对齐。 */
    public static final String ORCHESTRATION_RULE_VERSION = "orchestration-rule-v1.0.0";

    /** 中文说明：草稿版本格式前缀；实际版本由 topicId + 时间戳 + 序号组成。 */
    public static final String DRAFT_VERSION_PREFIX = "draft-v1";

    private TopicPageLimits() {
    }
}
