package com.devtools.whooksig.api;

public record WHookSigVerifyResultData(
        boolean valid,
        String matchedKeyVersion,
        String bodyDigest
) {

    /**
     * 创建验证结果数据。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：不持有原始体引用，仅存储摘要。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：只读数据对象，线程安全。
     */
    public static WHookSigVerifyResultData of(boolean valid, String matchedKeyVersion, String bodyDigest) {
        return new WHookSigVerifyResultData(valid, matchedKeyVersion, bodyDigest);
    }
}
