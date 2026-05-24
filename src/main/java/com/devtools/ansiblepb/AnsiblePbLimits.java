package com.devtools.ansiblepb;

/**
 * Ansible Playbook 摘要锁定上界与常量表。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与其他任务的上界无复写关系：
 * - 本任务专注于 Ansible Playbook YAML 解析与 task 展平
 * - include 深度守卫防止循环引用栈溢出
 * - 最大 task 数控制摘要输出体量
 */
public final class AnsiblePbLimits {

    /** 中文说明：单 playbook 最大 play 数；超过后解析阶段拒绝。 */
    public static final int MAX_PLAYS_PER_BOOK = 32;

    /** 中文说明：单 play 最大 task 数（含展开的 include）；超过后截断标记。 */
    public static final int MAX_TASKS_PER_PLAY = 256;

    /** 中文说明：单 playbook 最大总 task 数（含所有 play）；超过后拒绝。 */
    public static final int MAX_TOTAL_TASKS = 512;

    /** 中文说明：include/import 深度守卫；超过后记录 INCLUDE_DEPTH_EXCEEDED。 */
    public static final int MAX_INCLUDE_DEPTH = 8;

    /** 中文说明：单文件最大字节数；超过后 SIZE_REJECTED，防恶意输入。 */
    public static final int MAX_FILE_BYTES = 1024 * 1024;

    /** 中文说明：批量文件数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 16;

    /** 中文说明：单 task 名称最大字符数；用于摘要显示截断。 */
    public static final int MAX_TASK_NAME_CHARS = 128;

    /** 中文说明：Module 支持表版本号，用于发布闸门审计对齐，锁定后不可变。 */
    public static final String MODULE_TABLE_VERSION = "ansible-module-table-v1.0.0";

    /** 中文说明：摘要协议版本号，与其他任务版本语义独立。 */
    public static final String SUMMARY_VERSION = "ansiblepb-summary-v1.0.0";

    /** 中文说明：Vault 字段掩码字符；敏感值替换为 8 个星号。 */
    public static final String VAULT_MASK = "********";

    /** 中文说明：Ansible Vault 标识前缀；含此前缀的字符串视为敏感值。 */
    public static final String VAULT_PREFIX = "$ANSIBLE_VAULT";

    private AnsiblePbLimits() {
    }
}
