package com.devtools.shellescape;

/**
 * Shell 转义服务自定义异常类。
 *
 * <p>包含错误码和错误信息，用于区分不同类型的错误场景。
 * 错误码设计为可直接对外暴露，便于审计和自动化测试。
 *
 * <p>线程安全：不可变对象，线程安全。
 *
 * @since 1.0
 */
public class ShellEscapeException extends RuntimeException {

    private final String errorCode;

    /**
     * 构造 Shell 转义异常。
     *
     * @param errorCode 错误码，不可为 null 或空白
     * @param message 错误信息，不应包含用户原文的完整内容
     */
    public ShellEscapeException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /**
     * 构造 Shell 转义异常（带原因）。
     *
     * @param errorCode 错误码
     * @param message 错误信息
     * @param cause 原始异常
     */
    public ShellEscapeException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    /**
     * 获取错误码。
     *
     * <p>错误码对应关系：
     * <ul>
     *   <li>NULL_INPUT - 输入为空</li>
     *   <li>EMPTY_INPUT - 输入为空字符串</li>
     *   <li>INVALID_DIALECT - 非法的 Shell 方言</li>
     *   <li>INVALID_QUOTE_STYLE - 非法的引用风格</li>
     *   <li>INVALID_NESTING - 非法的嵌套结构</li>
     *   <li>VALUE_TOO_LONG - 单值超长</li>
     *   <li>BATCH_TOO_LARGE - 批次过大</li>
     *   <li>BATCH_PRODUCT_EXCEEDED - 批次累积超限</li>
     *   <li>UNSAFE_SEQUENCE - 检测到不安全序列</li>
     * </ul>
     *
     * @return 错误码，非 null
     */
    public String getErrorCode() {
        return errorCode;
    }
}
