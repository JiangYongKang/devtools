package com.devtools.k8smanifest;

/**
 * Kubernetes 清单校验锁定上界与支持资源类型常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 与其他任务包的职责差异：
 * - 本任务专注 Kubernetes 清单静态校验，不连接真实 apiserver
 * - 禁止跨包复写字段命名空间与错误码含义
 */
public final class K8sManifestLimits {

    /** 中文说明：单清单最大资源数上界；超过后拒绝，避免批量 DoS。 */
    public static final int MAX_RESOURCES_PER_MANIFEST = 500;

    /** 中文说明：YAML/JSON 最大嵌套深度守卫；超过后拒绝，避免栈递归。 */
    public static final int MAX_NESTING_DEPTH = 32;

    /** 中文说明：单清单文件最大字节数；超过直接拒绝，避免大内存占用。 */
    public static final int MAX_MANIFEST_BYTES = 2 * 1024 * 1024;

    /** 中文说明：批量请求文件数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 32;

    /** 中文说明：OpenAPI schema 占位版本号，用于校验与审计对齐。 */
    public static final String SCHEMA_VERSION = "k8s-openapi-v1.27-placeholder";

    /** 中文说明：校验规则版本号，用于发布闸门审计对齐。 */
    public static final String VALIDATION_RULES_VERSION = "validation-rules-v1.0.0";

    /** 中文说明：OpenAPI schema 完整度声明：占位实现，非完整 OpenAPI 校验。 */
    public static final String SCHEMA_COMPLETENESS = "PLACEHOLDER";

    /** 中文说明：OpenAPI schema 置信级别：LOW（仅结构占位）。 */
    public static final String SCHEMA_CONFIDENCE = "LOW";

    private K8sManifestLimits() {
    }
}
