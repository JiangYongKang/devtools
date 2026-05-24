package com.devtools.tfdiag;

/**
 * Terraform/HCL 依赖图分析锁定上界与配置常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 静态图分析边界声明：
 * - 不执行 terraform plan；
 * - 不访问真实 state 或 provider；
 * - 仅对输入文本做静态引用分析。
 *
 * 最坏情况 resource 数上界：MAX_RESOURCES_PER_FILE * MAX_BATCH_FILES，超过后拒绝。
 * module 深度最坏情况：MAX_MODULE_DEPTH 层嵌套，超过后截断并标记。
 */
public final class TfDiagLimits {

    /** 中文说明：单文件最大 resource 数；超过后解析阶段拒绝，避免过大图结构。 */
    public static final int MAX_RESOURCES_PER_FILE = 1000;

    /** 中文说明：最大 module 嵌套深度；超过后标记为截断，不继续深入解析。 */
    public static final int MAX_MODULE_DEPTH = 10;

    /** 中文说明：单文件最大字节数；用于输入体量拒绝。 */
    public static final int MAX_FILE_BYTES = 1024 * 1024;

    /** 中文说明：批量文件数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_FILES = 32;

    /** 中文说明：是否解析 data source 边；true 时 data "TYPE" "NAME" 引用计入图。 */
    public static final boolean PARSE_DATA_SOURCES = true;

    /** 中文说明：解析器版本号，用于审计对齐；相同版本与输入下边列表与环 witness 确定。 */
    public static final String PARSER_VERSION = "tfdiag-parser-v1.0.0";

    /** 中文说明：资源地址长度上界；用于截断显示。 */
    public static final int MAX_ADDRESS_LENGTH = 128;

    /** 中文说明：环 witness 最大长度；超过后截断循环路径显示。 */
    public static final int MAX_CYCLE_WITNESS_LENGTH = 100;

    private TfDiagLimits() {
    }
}
