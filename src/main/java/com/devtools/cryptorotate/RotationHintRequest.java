package com.devtools.cryptorotate;

import java.time.LocalDate;

/**
 * 轮换提示请求。
 * 线程安全：record 不可变，线程安全。
 */
public record RotationHintRequest(
        AlgorithmFamily family,
        Integer keySize,
        String curveName,
        LocalDate creationDate
) {}
