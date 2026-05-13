package com.devtools.oauth2cc;

/**
 * OAuth2 客户端凭证流自定义异常。
 * 线程安全：仅携带不可变错误信息，线程安全。
 */
public class OAuth2CcException extends RuntimeException {

    private final String errorCode;
    private final String errorMessage;
    private final int httpStatus;

    /**
     * 创建异常实例。
     * 并发去重互斥范围：无，异常仅为值对象。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public OAuth2CcException(String errorCode, String errorMessage) {
        this(errorCode, errorMessage, 400);
    }

    /**
     * 创建带 HTTP 状态码的异常实例。
     * 并发去重互斥范围：无，异常仅为值对象。
     * 时钟 skew 假设：无。
     * 最坏情况单次刷新链路上界：无。
     */
    public OAuth2CcException(String errorCode, String errorMessage, int httpStatus) {
        super(errorMessage);
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.httpStatus = httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
