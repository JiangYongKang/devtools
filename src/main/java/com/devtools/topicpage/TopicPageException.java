package com.devtools.topicpage;

/**
 * 专题页面编排服务统一异常。
 * 错误码枚举覆盖：
 * - INVALID_FORMAT：编排 JSON 格式非法（结构、标识符等）。
 * - UNKNOWN_COMPONENT_TYPE：组件类型未在组件类型表中登记。
 * - CYCLE_BLOCKED：存在环状依赖且 failOnCycle=true，阻断保存。
 * - LAYOUT_CONFLICT：组件布局约束冲突（如栅格超限、容器嵌套非法）。
 * - DRAFT_TOO_LARGE：草稿字节超出 MAX_DRAFT_BYTES。
 * - SIZE_REJECTED：组件数、依赖边数、批量条数超出 DOC 锁定上界。
 * - RULE_VERSION_MISMATCH：规则版本与 ACTIVE 版本不一致。
 * - MISSING_REQUIRED：缺失必选组件类型（如 PAGE_HEADER 必须存在）。
 *
 * 与其他任务差异：三包禁止跨包复写错误码含义，本类命名空间独立。
 */
public class TopicPageException extends RuntimeException {

    public enum ErrorCode {
        INVALID_FORMAT,
        UNKNOWN_COMPONENT_TYPE,
        CYCLE_BLOCKED,
        LAYOUT_CONFLICT,
        DRAFT_TOO_LARGE,
        SIZE_REJECTED,
        RULE_VERSION_MISMATCH,
        MISSING_REQUIRED
    }

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 中文说明：错误码与辅助明细用于 HTTP 门面与批量部分失败索引映射，
     * 环检测是否完备在 Service 注释中说明，此处仅承载语义载体。
     */
    public TopicPageException(ErrorCode errorCode, String message, String detail) {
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
