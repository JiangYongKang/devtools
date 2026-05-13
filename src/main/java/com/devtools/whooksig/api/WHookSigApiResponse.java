package com.devtools.whooksig.api;

public record WHookSigApiResponse<T>(
        boolean success,
        T data,
        String errorCode,
        String errorMessage
) {

    /**
     * 创建成功响应。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：不持有原始体引用。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：只读响应对象，线程安全。
     */
    public static <T> WHookSigApiResponse<T> success(T data) {
        return new WHookSigApiResponse<>(true, data, null, null);
    }

    /**
     * 创建错误响应。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：不持有原始体引用。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：只读响应对象，线程安全。
     */
    public static <T> WHookSigApiResponse<T> error(String errorCode, String errorMessage) {
        return new WHookSigApiResponse<>(false, null, errorCode, errorMessage);
    }
}
