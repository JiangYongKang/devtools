package com.devtools.composetopo;

/**
 * Docker Compose YAML 服务依赖拓扑服务统一异常。
 * 错误码枚举覆盖：
 * - INVALID_YAML：Compose YAML 非有效格式或结构损坏（禁止静默 best-effort 修复）。
 * - SIZE_REJECTED：服务数、文件字节数、批量条数超出 DOC 锁定上界。
 * - CYCLE_DETECTED：检测到 depends_on 循环依赖，必须返回环 witness。
 * - UNKNOWN_SERVICE_REF：依赖引用不存在的服务名，返回未知引用列表。
 * - EMPTY_SERVICES：Compose 文件无 services 字段，返回显式空态码。
 * - UNSUPPORTED_CONSTRUCT：出现子集外的构造（但仍会尽力生成拓扑）。
 *
 * 与其他任务命名空间独立，禁止跨包复写错误码含义。
 */
public class ComposeTopoException extends RuntimeException {

    public enum ErrorCode {
        INVALID_YAML,
        SIZE_REJECTED,
        CYCLE_DETECTED,
        UNKNOWN_SERVICE_REF,
        EMPTY_SERVICES,
        UNSUPPORTED_CONSTRUCT
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射，
     * 环检测是否静默仅在 Service 注释中说明，此处仅承载语义载体。
     */
    public ComposeTopoException(ErrorCode errorCode, String message, String detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getDetail() {
        return detail;
    }
}
