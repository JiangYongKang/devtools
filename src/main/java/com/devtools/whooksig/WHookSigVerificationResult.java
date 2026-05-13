package com.devtools.whooksig;

public record WHookSigVerificationResult(
        boolean valid,
        String errorCode,
        String errorMessage,
        String matchedKeyVersion,
        byte[] rawBody
) {

    /**
     * 创建验证成功结果。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：保存原始体引用，供调用方安全访问，调用方负责生命周期。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：只读结果快照，不可变。
     */
    public static WHookSigVerificationResult success(String matchedKeyVersion, byte[] rawBody) {
        return new WHookSigVerificationResult(true, null, null, matchedKeyVersion, rawBody);
    }

    /**
     * 创建验证失败结果。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：原始体为 null，禁止传递未经验证的体。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：只读结果快照，不可变。
     */
    public static WHookSigVerificationResult failure(String errorCode, String errorMessage) {
        return new WHookSigVerificationResult(false, errorCode, errorMessage, null, null);
    }

    /**
     * 创建验证失败结果（带体引用的场景仅用于重放检测，实际下游不应使用）。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：原始体为 null，禁止传递未经验证的体。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：只读结果快照，不可变。
     */
    public static WHookSigVerificationResult failure(String errorCode, String errorMessage, byte[] rawBody) {
        return new WHookSigVerificationResult(false, errorCode, errorMessage, null, rawBody);
    }
}
