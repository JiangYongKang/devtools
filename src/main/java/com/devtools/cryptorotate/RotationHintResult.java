package com.devtools.cryptorotate;

import java.time.LocalDate;

/**
 * 轮换提示结果。
 * 线程安全：record 不可变，线程安全。
 */
public record RotationHintResult(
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
