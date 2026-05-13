package com.devtools.cryptorotate;

/**
 * 密钥导出格式枚举。
 * 线程安全：枚举类线程安全，只读。
 * 曲线名大小写规范化：PEM 格式中曲线名大小写遵循 JCA 标准。
 */
public enum KeyFormat {

    /** PEM 格式：-----BEGIN...----- 格式 */
    PEM,

    /** DER 格式：二进制 ASN.1 编码，Base64 输出 */
    DER_BASE64,

    /** 原始字节的 Base64 编码（仅对称密钥） */
    RAW_BASE64
}
