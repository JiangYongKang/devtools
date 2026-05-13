package com.devtools.cryptorotate;

/**
 * 单个密钥生成请求（服务层）。
 * 线程安全：record 不可变，线程安全。
 * 曲线名大小写规范化：curveName 在传入后会被规范化为小写。
 */
public record KeyRequest(
        AlgorithmFamily family,
        Integer keySize,
        String curveName,
        KeyFormat format,
        String keyId,
        String description,
        String templateVersion
) {

    /**
     * 规范化曲线名。
     * 随机源质量假设：字符串处理，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：返回字符串长度与输入相同。
     */
    public String normalizedCurveName() {
        return curveName == null ? null : curveName.toLowerCase();
    }
}
