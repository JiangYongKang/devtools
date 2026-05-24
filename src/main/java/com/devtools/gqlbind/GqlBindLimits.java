package com.devtools.gqlbind;

/**
 * GraphQL 变量绑定检查锁定上界与方言子集常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与任务 030 查询排版、109 OpenAPI 边界的差异已在 DOC 声明：
 * - 030 负责查询格式化缩进，本任务不做 token 级排版复写。
 * - 109 负责 OpenAPI $ref 语义，本任务不读取 $ref 或修改其缩进。
 * - 三包禁止跨包复写解析或语义逻辑。
 */
public final class GqlBindLimits {

    /** 中文说明：单文档最大 operation 数；超过后解析阶段拒绝，不进入变量绑定检查。 */
    public static final int MAX_OPERATIONS_PER_DOCUMENT = 64;

    /** 中文说明：单 operation 最大变量数；超过后解析阶段拒绝，避免恶意构造。 */
    public static final int MAX_VARIABLES_PER_OPERATION = 128;

    /** 中文说明：单文档最大字节数（UTF-8）；用于拒绝超大文档，保护解析器内存。 */
    public static final int MAX_DOCUMENT_BYTES = 1024 * 1024;

    /** 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：标识符最长字符数；operation 名、变量名、fragment 名均受此约束。 */
    public static final int MAX_IDENTIFIER_CHARS = 128;

    /** 中文说明：AST 递归深度守卫；超过后拒绝，避免栈溢出。 */
    public static final int MAX_AST_DEPTH = 64;

    /** 中文说明：单文档最大 fragment 数；用于限制 fragment 展开复杂度。 */
    public static final int MAX_FRAGMENTS_PER_DOCUMENT = 32;

    /** 中文说明：GraphQL 语法子集版本号，仅支持 V1，运行时不可变。 */
    public static final String DIALECT_VERSION = "graphql-bind-v1.0.0";

    /** 中文说明：inline fragment 变量规则版本号，用于发布闸门审计对齐。 */
    public static final String INLINE_FRAGMENT_RULE_VERSION = "inline-fragment-v1.0.0";

    private GqlBindLimits() {
    }
}
