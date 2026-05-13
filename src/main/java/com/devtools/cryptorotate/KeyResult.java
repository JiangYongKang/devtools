package com.devtools.cryptorotate;

import java.time.LocalDate;

/**
 * 单个密钥生成结果（服务层）。
 * 线程安全：record 不可变，线程安全。
 * 私钥不落日志：privateKeyMaterial 标记为敏感，仅用于受控输出字段。
 */
public record KeyResult(
        boolean success,
        String keyId,
        AlgorithmFamily family,
        Integer keySize,
        String curveName,
        KeyFormat format,
        String publicKeyFingerprint,
        String parameterDigest,
        String publicKeyMaterial,
        String privateKeyMaterial,
        boolean hasDeprecationWarning,
        DeprecationLevel deprecationLevel,
        String deprecationMessage,
        Integer recommendedRotationDays,
        LocalDate recommendedRotateBy,
        String errorCode,
        String errorMessage
) {

    /**
     * 创建成功结果（对称密钥）。
     * 随机源质量假设：依赖调用方的 SecureRandom 质量。
     * 敏感缓冲区清零义务：调用方需确保已清理中间缓冲区。
     * 最坏情况编码输出长度上界：JSON 约 1-2KB（取决于密钥大小）。
     */
    public static KeyResult successSymmetric(
            String keyId,
            AlgorithmFamily family,
            Integer keySize,
            KeyFormat format,
            String parameterDigest,
            String keyMaterial,
            DeprecationCalendar.AlgorithmDeprecationInfo deprecationInfo
    ) {
        LocalDate now = LocalDate.now();
        Integer rotationDays = deprecationInfo.getRecommendedRotationDays();
        return new KeyResult(
                true, keyId, family, keySize, null, format,
                null, parameterDigest, keyMaterial, keyMaterial,
                deprecationInfo.level().hasWarning(),
                deprecationInfo.level(),
                deprecationInfo.description(),
                rotationDays,
                now.plusDays(rotationDays),
                null, null
        );
    }

    /**
     * 创建成功结果（非对称密钥对）。
     * 随机源质量假设：依赖调用方的 SecureRandom 质量。
     * 敏感缓冲区清零义务：调用方需确保已清理中间私钥缓冲区。
     * 最坏情况编码输出长度上界：JSON 约 2-4KB（取决于密钥大小）。
     */
    public static KeyResult successAsymmetric(
            String keyId,
            AlgorithmFamily family,
            Integer keySize,
            String curveName,
            KeyFormat format,
            String publicKeyFingerprint,
            String parameterDigest,
            String publicKeyMaterial,
            String privateKeyMaterial,
            DeprecationCalendar.AlgorithmDeprecationInfo deprecationInfo
    ) {
        LocalDate now = LocalDate.now();
        Integer rotationDays = deprecationInfo.getRecommendedRotationDays();
        return new KeyResult(
                true, keyId, family, keySize, curveName, format,
                publicKeyFingerprint, parameterDigest, publicKeyMaterial, privateKeyMaterial,
                deprecationInfo.level().hasWarning(),
                deprecationInfo.level(),
                deprecationInfo.description(),
                rotationDays,
                now.plusDays(rotationDays),
                null, null
        );
    }

    /**
     * 创建错误结果。
     * 随机源质量假设：仅错误信息，无敏感数据。
     * 敏感缓冲区清零义务：无。
     * 最坏情况编码输出长度上界：JSON 约 500 字节。
     */
    public static KeyResult error(
            String keyId,
            AlgorithmFamily family,
            String errorCode,
            String errorMessage
    ) {
        return new KeyResult(
                false, keyId, family, null, null, null,
                null, null, null, null,
                false, DeprecationLevel.NONE, null,
                null, null,
                errorCode, errorMessage
        );
    }
}

/**
 * 批量密钥生成结果（服务层）。
 * 线程安全：record 不可变，线程安全。
 */
record BatchKeyResult(
        boolean allSuccess,
        int totalCount,
        int successCount,
        int errorCount,
        String templateVersion,
        String batchDigest,
        List<KeyResult> items
) {}

/**
 * 轮换提示结果。
 * 线程安全：record 不可变，线程安全。
 */
record RotationHintResult(
        AlgorithmFamily family,
        Integer keySize,
        String curveName,
        DeprecationLevel deprecationLevel,
        String deprecationMessage,
        Integer recommendedRotationDays,
        LocalDate recommendedRotateBy,
        LocalDate estimatedExpiryDate,
        boolean isDeprecationImminent
) {}
