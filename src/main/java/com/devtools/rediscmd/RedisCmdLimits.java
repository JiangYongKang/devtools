package com.devtools.rediscmd;

/**
 * Redis 命令注释解析锁定上界与命令表版本常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与任务 052 分布式缓存封装的差异：
 * - 052 负责键命名约定与缓存操作；本任务仅做只读文本分析，不连接真实 Redis。
 * - 本任务不跨包复写 052 的键前缀约定为命令语义，仅在注释中声明边界。
 *
 * 最坏情况条数上界：MAX_COMMANDS_PER_REQUEST * MAX_BATCH_ITEMS，超过后拒绝。
 */
public final class RedisCmdLimits {

    /** 中文说明：单次请求最大命令条数；超过后解析阶段拒绝，避免整脚本物化。 */
    public static final int MAX_COMMANDS_PER_REQUEST = 10000;

    /** 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：单键采样长度上界；超过后截断显示并加省略号。 */
    public static final int MAX_KEY_SAMPLE_LENGTH = 64;

    /** 中文说明：单条命令行最大字符数；用于 RESP 二进制片段静默检测。 */
    public static final int MAX_LINE_LENGTH = 65536;

    /** 中文说明：掩码显示的前后保留字符数；AUTH 口令按此规则处理。 */
    public static final int MASK_REVEAL_CHARS = 2;

    /** 中文说明：命令表版本号，用于发布闸门审计对齐；相同版本与输入下注释列表确定。 */
    public static final String COMMAND_TABLE_VERSION = "redis-cmd-table-v1.0.0";

    /** 中文说明：是否解析管道 MULTI/EXEC 块；true 时作为块边界标记，false 时作为普通命令。 */
    public static final boolean PARSE_MULTI_EXEC_BLOCK = true;

    private RedisCmdLimits() {
    }
}
