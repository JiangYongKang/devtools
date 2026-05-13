package com.devtools.cryptorotate;

/**
 * 自定义异常：用于密码学密钥生成与轮换中的业务错误。
 * 随机源质量假设：异常体中不包含任何密钥材料，仅包含错误上下文。
 * 敏感缓冲区清零义务：抛出前调用者需确保已清理敏感缓冲区。
 * 最坏情况编码输出长度上界：异常体 JSON 序列化小于 2KB。
 */
public class CryptoRotateException extends RuntimeException {

    private final String errorCode;

    /**
     * 构造方法。
     * 随机源质量假设：仅用于错误报告，无敏感数据。
     * 敏感缓冲区清零义务：无额外缓冲区需清理。
     * 最坏情况编码输出长度上界：异常消息小于 1KB。
     */
    public CryptoRotateException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /**
     * 构造方法（带原因）。
     * 随机源质量假设：原因异常可能来自 JCA 层，无敏感数据。
     * 敏感缓冲区清零义务：无额外缓冲区需清理。
     * 最坏情况编码输出长度上界：异常消息加堆栈小于 4KB（仅本地日志）。
     */
    public CryptoRotateException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
