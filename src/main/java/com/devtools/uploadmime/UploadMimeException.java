package com.devtools.uploadmime;

/**
 * 上传 MIME 校验异常。
 * 
 * 契约：
 * - 错误码与错误体字段与 DOC 一致
 * - 冲突场景显式报告，禁止静默降级
 * 
 * 线程安全：无状态，异常实例用于单次错误传递
 */
public class UploadMimeException extends RuntimeException {

    private final String errorCode;
    private final String errorDetail;

    /**
     * 创建异常实例。
     * 常量时间构造，不涉及 IO 或递归
     * 最坏情况复杂度：O(1)
     */
    public UploadMimeException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = null;
    }

    /**
     * 创建带详情的异常实例。
     * 常量时间构造，用于对账和可重试提示
     * 最坏情况复杂度：O(1)
     */
    public UploadMimeException(String errorCode, String message, String errorDetail) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = errorDetail;
    }

    /**
     * 获取错误码。
     * 常量时间返回
     * 最坏情况复杂度：O(1)
     */
    public String getErrorCode() {
        return errorCode;
    }

    /**
     * 获取错误详情。
     * 常量时间返回，用于可对账的拒绝原因
     * 最坏情况复杂度：O(1)
     */
    public String getErrorDetail() {
        return errorDetail;
    }
}
