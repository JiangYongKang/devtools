package com.devtools.cryptorotate;

/**
 * 支持的算法族枚举。
 * 线程安全：枚举类线程安全，只读。
 * 弃用日历快照：此枚举为弃用日历的基础切片，与 DeprecationCalendar 保持一致。
 * 曲线名大小写规范化：ECDSA 曲线名在参数层进行小写规范化，见 KeyRequest 注释。
 */
public enum AlgorithmFamily {

    /** 对称加密算法 AES */
    AES,

    /** 对称加密算法 3DES（已弃用） */
    DEPRECATED_3DES,

    /** 非对称 RSA 算法 */
    RSA,

    /** 非对称 ECDSA 算法 */
    ECDSA,

    /** 非对称 EdDSA 算法（Ed25519 等） */
    EDDSA;

    /**
     * 判断是否为对称算法。
     * 随机源质量假设：仅读枚举，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：布尔值。
     */
    public boolean isSymmetric() {
        return this == AES || this == DEPRECATED_3DES;
    }

    /**
     * 判断是否为非对称算法。
     * 随机源质量假设：仅读枚举，无随机源依赖。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：布尔值。
     */
    public boolean isAsymmetric() {
        return !isSymmetric();
    }
}
