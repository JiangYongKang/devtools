package com.devtools.ftquery;

/**
 * 自定义异常：包含错误码和错误信息。
 * 线程安全：异常实例不可变，线程安全。
 */
public class FtQueryException extends RuntimeException {

    private final String errorCode;

    /**
     * 构造异常。
     * 转义完备性假设：错误消息不进行转义，仅作为可读说明。
     * 拒绝策略：错误码与 DOC 中定义的一致。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param errorCode 错误码
     * @param message 错误消息
     */
    public FtQueryException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /**
     * 构造异常（带原因）。
     * 转义完备性假设：错误消息不进行转义。
     * 拒绝策略：错误码与 DOC 中定义的一致。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @param errorCode 错误码
     * @param message 错误消息
     * @param cause 原因
     */
    public FtQueryException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    /**
     * 获取错误码。
     * 转义完备性假设：错误码为固定字符串。
     * 拒绝策略：无。
     * 最坏情况树遍历节点数上界：O(1)。
     *
     * @return 错误码
     */
    public String getErrorCode() {
        return errorCode;
    }
}
