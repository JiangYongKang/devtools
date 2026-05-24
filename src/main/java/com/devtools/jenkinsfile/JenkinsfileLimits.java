package com.devtools.jenkinsfile;

/**
 * Jenkinsfile 声明式/脚本式片段解析锁定上界与 DSL 子集常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与其他任务差异：
 * - 本任务专注 Jenkinsfile 静态分析与 stage 树构建，职责正交。
 * - 禁止跨包复写字段命名空间与错误码含义。
 */
public final class JenkinsfileLimits {

    /** 中文说明：单 Jenkinsfile 最大 stage 数上界；超过后拒绝，避免 stage 树爆炸。 */
    public static final int MAX_STAGES = 128;

    /** 中文说明：parallel 嵌套最大深度守卫；超过后拒绝，避免嵌套爆炸。 */
    public static final int MAX_PARALLEL_DEPTH = 8;

    /** 中文说明：单 Jenkinsfile 最大字节数；超过直接拒绝，避免大内存占用。 */
    public static final int MAX_FILE_BYTES = 131072;

    /** 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：单 stage 内步骤计数上界；用于检测步骤爆炸。 */
    public static final int MAX_STEPS_PER_STAGE = 512;

    /** 中文说明：credentials 字符串掩码规则匹配关键字列表。 */
    public static final String[] CREDENTIALS_KEYWORDS = {
            "credentials", "secret", "password", "token", "apiKey", "apikey"
    };

    /** 中文说明：Jenkinsfile DSL 子集版本号，仅支持声明式 pipeline 通用子集，运行时不可变。 */
    public static final String DSL_SUBSET_VERSION = "jenkinsfile-subset-v2.375";

    /** 中文说明：解析规则版本号，用于发布闸门审计对齐。 */
    public static final String PARSE_RULES_VERSION = "parse-rules-v1.0.0";

    private JenkinsfileLimits() {
    }
}
