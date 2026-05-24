package com.devtools.dagsched;

/**
 * DAG 调度治理异常。
 * 禁止对环静默输出合法全序；环检测必须抛出异常或返回明确 witness。
 *
 * 错误码与 HTTP 状态映射：
 * - INVALID_DEP_SYNTAX: 400 Bad Request
 * - CYCLE_DETECTED: 400 Bad Request
 * - ILLEGAL_NODE_REF: 400 Bad Request
 * - SIZE_REJECTED: 413 Payload Too Large
 * - NULL_INPUT: 400 Bad Request
 */
public class DagSchedException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    public DagSchedException(ErrorCode errorCode, String message, String detail) {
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

    public enum ErrorCode {
        /** 依赖语法错误：无法解析 task_a >> task_b 格式。 */
        INVALID_DEP_SYNTAX,
        /** 环检测：发现依赖环，附 witness 路径。 */
        CYCLE_DETECTED,
        /** 非法节点引用：边引用未声明的节点。 */
        ILLEGAL_NODE_REF,
        /** 体量拒绝：节点/边数超过上界。 */
        SIZE_REJECTED,
        /** 空输入：null 或空文本。 */
        NULL_INPUT,
        /** 非法节点名称：格式或长度不符合要求。 */
        INVALID_NODE_NAME
    }
}
