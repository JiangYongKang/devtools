package com.devtools.imagebatch;

/**
 * 图片批处理异常。
 * 
 * 契约：
 * - 错误码与错误体字段与 DOC_081 一致
 * - 冲突或非法参数显式报告，包含策略指纹与可重试边界
 * - 禁止在部分失败时返回与总览不一致的成功计数
 * 
 * 线程安全：无状态，异常实例用于单次错误传递
 */
public class ImageBatchException extends RuntimeException {

    private final String errorCode;
    private final String errorDetail;
    private final String policyFingerprint;
    private final Boolean retryable;

    /**
     * 创建异常实例。
     * 常量时间构造，不涉及 IO 或递归
     * 像素与内存假设：无额外像素或内存分配
     * 线程安全边界：异常实例线程不可共享
     * 取消协作语义：不影响取消状态
     * 最坏情况复杂度：O(1)
     */
    public ImageBatchException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = null;
        this.policyFingerprint = null;
        this.retryable = null;
    }

    /**
     * 创建带详情的异常实例。
     * 用于对账和可重试提示
     * 像素与内存假设：无额外像素或内存分配
     * 线程安全边界：异常实例线程不可共享
     * 取消协作语义：不影响取消状态
     * 最坏情况复杂度：O(1)
     */
    public ImageBatchException(String errorCode, String message, String errorDetail) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = errorDetail;
        this.policyFingerprint = null;
        this.retryable = null;
    }

    /**
     * 创建带策略指纹的异常实例。
     * 用于冲突场景，便于 CDN 回源对账
     * 像素与内存假设：无额外像素或内存分配
     * 线程安全边界：异常实例线程不可共享
     * 取消协作语义：不影响取消状态
     * 最坏情况复杂度：O(1)
     */
    public ImageBatchException(String errorCode, String message, String errorDetail, String policyFingerprint, Boolean retryable) {
        super(message);
        this.errorCode = errorCode;
        this.errorDetail = errorDetail;
        this.policyFingerprint = policyFingerprint;
        this.retryable = retryable;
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
     * 用于可对账的拒绝原因
     * 最坏情况复杂度：O(1)
     */
    public String getErrorDetail() {
        return errorDetail;
    }

    /**
     * 获取策略指纹。
     * 用于冲突场景对账
     * 最坏情况复杂度：O(1)
     */
    public String getPolicyFingerprint() {
        return policyFingerprint;
    }

    /**
     * 获取可重试标志。
     * null 表示无明确提示
     * 最坏情况复杂度：O(1)
     */
    public Boolean isRetryable() {
        return retryable;
    }
}
