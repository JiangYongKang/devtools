package com.devtools.whooksig;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

public class WHookSigCoreVerifier {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String ERROR_CODE_MISSING_TIMESTAMP = "MISSING_TIMESTAMP";
    private static final String ERROR_CODE_MISSING_SIGNATURE = "MISSING_SIGNATURE";
    private static final String ERROR_CODE_INVALID_TIMESTAMP = "INVALID_TIMESTAMP";
    private static final String ERROR_CODE_TIMESTAMP_EXPIRED = "TIMESTAMP_EXPIRED";
    private static final String ERROR_CODE_TIMESTAMP_TOO_FUTURE = "TIMESTAMP_TOO_FUTURE";
    private static final String ERROR_CODE_SIGNATURE_MISMATCH = "SIGNATURE_MISMATCH";
    private static final String ERROR_CODE_BODY_TOO_LARGE = "BODY_TOO_LARGE";
    private static final String ERROR_CODE_INVALID_SIGNATURE_ENCODING = "INVALID_SIGNATURE_ENCODING";
    private static final String ERROR_CODE_NO_AVAILABLE_KEY = "NO_AVAILABLE_KEY";

    private final WHookSigConfig config;
    private final Clock clock;

    /**
     * 创建默认时钟的验证器。
     * 常量时间比对义务：使用内置 MessageDigest.isEqual 进行常量时间比对。
     * 原始体引用生命周期：不持有原始体引用，仅在验证方法中使用调用方传入的引用。
     * 最坏情况规范化扫描时间上界：签名规范化仅扫描签名前缀，O(n)，n 为签名长度。
     * 线程安全：无状态服务，配置为只读快照，线程安全。
     */
    public WHookSigCoreVerifier(WHookSigConfig config) {
        this(config, Clock.systemUTC());
    }

    /**
     * 创建指定时钟的验证器（用于测试替身）。
     * 常量时间比对义务：使用内置 MessageDigest.isEqual 进行常量时间比对。
     * 原始体引用生命周期：不持有原始体引用，仅在验证方法中使用调用方传入的引用。
     * 最坏情况规范化扫描时间上界：签名规范化仅扫描签名前缀，O(n)，n 为签名长度。
     * 线程安全：无状态服务，配置为只读快照，线程安全。
     */
    public WHookSigCoreVerifier(WHookSigConfig config, Clock clock) {
        this.config = config;
        this.clock = clock;
    }

    /**
     * 验证入站回调签名。
     * 常量时间比对义务：使用 MessageDigest.isEqual 进行签名比对，避免时序攻击。
     * 原始体引用生命周期：原始体引用在结果中返回，调用方负责其生命周期。
     * 最坏情况规范化扫描时间上界：O(n)，n 为签名长度（去除前缀和空白）。
     * 线程安全：无状态，线程安全。
     * 密钥轮换契约：尝试所有配置的密钥版本，找到匹配的版本即返回，支持双活验证。
     */
    public WHookSigVerificationResult verify(
            Map<String, String> headers,
            byte[] rawBody,
            Supplier<String> requestedKeyVersion
    ) {
        String timestamp = headers.get(WHookSigConfig.TIMESTAMP_HEADER);
        if (timestamp == null || timestamp.isBlank()) {
            return WHookSigVerificationResult.failure(
                    ERROR_CODE_MISSING_TIMESTAMP,
                    "Missing required header: " + WHookSigConfig.TIMESTAMP_HEADER
            );
        }

        String signature = headers.get(WHookSigConfig.SIGNATURE_HEADER);
        if (signature == null || signature.isBlank()) {
            return WHookSigVerificationResult.failure(
                    ERROR_CODE_MISSING_SIGNATURE,
                    "Missing required header: " + WHookSigConfig.SIGNATURE_HEADER
            );
        }

        if (rawBody != null && rawBody.length > config.maxBodyBytes()) {
            return WHookSigVerificationResult.failure(
                    ERROR_CODE_BODY_TOO_LARGE,
                    "Body too large: " + rawBody.length + " bytes (max: " + config.maxBodyBytes() + ")"
            );
        }

        long timestampSeconds;
        try {
            timestampSeconds = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException e) {
            return WHookSigVerificationResult.failure(
                    ERROR_CODE_INVALID_TIMESTAMP,
                    "Invalid timestamp format: " + timestamp
            );
        }

        WHookSigVerificationResult timeResult = verifyTimeWindow(timestampSeconds);
        if (!timeResult.valid()) {
            return WHookSigVerificationResult.failure(timeResult.errorCode(), timeResult.errorMessage(), rawBody);
        }

        String normalizedSignature = normalizeSignature(signature);
        byte[] decodedSignature;
        try {
            decodedSignature = hexToBytes(normalizedSignature);
        } catch (IllegalArgumentException e) {
            return WHookSigVerificationResult.failure(
                    ERROR_CODE_INVALID_SIGNATURE_ENCODING,
                    "Invalid signature encoding: not valid hex"
            );
        }

        String expectedVersion = requestedKeyVersion != null ? requestedKeyVersion.get() : null;

        if (expectedVersion != null && !expectedVersion.isBlank()) {
            byte[] key = config.keyVersions().get(expectedVersion);
            if (key != null) {
                if (verifySingleKey(key, timestampSeconds, rawBody, decodedSignature)) {
                    return WHookSigVerificationResult.success(expectedVersion, rawBody);
                }
            }
            return WHookSigVerificationResult.failure(
                    ERROR_CODE_SIGNATURE_MISMATCH,
                    "Signature mismatch for key version: " + expectedVersion
            );
        }

        for (Map.Entry<String, byte[]> entry : config.keyVersions().entrySet()) {
            if (verifySingleKey(entry.getValue(), timestampSeconds, rawBody, decodedSignature)) {
                return WHookSigVerificationResult.success(entry.getKey(), rawBody);
            }
        }

        return WHookSigVerificationResult.failure(
                ERROR_CODE_SIGNATURE_MISMATCH,
                "Signature mismatch for all available key versions"
        );
    }

    /**
     * 验证时间窗口。
     * 常量时间比对义务：无直接比对操作，仅做整数比较。
     * 原始体引用生命周期：无原始体引用。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：无状态，线程安全。
     */
    private WHookSigVerificationResult verifyTimeWindow(long timestampSeconds) {
        Instant now = Instant.now(clock);
        long nowSeconds = now.getEpochSecond();

        if (timestampSeconds > nowSeconds + config.allowedClockSkewSeconds()) {
            return WHookSigVerificationResult.failure(
                    ERROR_CODE_TIMESTAMP_TOO_FUTURE,
                    "Timestamp too far in the future"
            );
        }

        long earliestAllowed = nowSeconds - config.replayWindowSeconds() - config.allowedClockSkewSeconds();
        if (timestampSeconds < earliestAllowed) {
            return WHookSigVerificationResult.failure(
                    ERROR_CODE_TIMESTAMP_EXPIRED,
                    "Timestamp expired"
            );
        }

        return WHookSigVerificationResult.success(null, null);
    }

    /**
     * 使用单个密钥验证签名。
     * 常量时间比对义务：使用 MessageDigest.isEqual 进行常量时间比对。
     * 原始体引用生命周期：仅在本方法中使用，不持久化。
     * 最坏情况规范化扫描时间上界：O(n)，n 为签名长度。
     * 线程安全：无状态，线程安全。
     */
    private boolean verifySingleKey(
            byte[] key,
            long timestampSeconds,
            byte[] rawBody,
            byte[] decodedSignature
    ) {
        try {
            byte[] expectedSignature = computeSignature(key, timestampSeconds, rawBody);
            return MessageDigest.isEqual(expectedSignature, decodedSignature);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            return false;
        }
    }

    /**
     * 规范化签名格式。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：无原始体引用。
     * 最坏情况规范化扫描时间上界：O(n)，n 为签名长度（去除前缀、空白和大小写）。
     * 线程安全：无状态，线程安全。
     */
    private String normalizeSignature(String signature) {
        String normalized = signature.trim();
        String lower = normalized.toLowerCase(Locale.ROOT);
        if (lower.startsWith("sha256=")) {
            normalized = normalized.substring(7);
        } else if (lower.startsWith("hmacsha256=")) {
            normalized = normalized.substring(11);
        } else if (lower.startsWith("v1=")) {
            normalized = normalized.substring(3);
        }
        return normalized.trim();
    }

    /**
     * 计算 HMAC-SHA256 签名。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：仅在本方法中使用，不持久化。
     * 最坏情况规范化扫描时间上界：无扫描。
     * 线程安全：无状态，线程安全。
     */
    private byte[] computeSignature(byte[] key, long timestampSeconds, byte[] rawBody)
            throws NoSuchAlgorithmException, InvalidKeyException {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        SecretKeySpec secretKeySpec = new SecretKeySpec(key, HMAC_ALGORITHM);
        mac.init(secretKeySpec);

        String timestampStr = Long.toString(timestampSeconds);
        byte[] timestampBytes = timestampStr.getBytes(StandardCharsets.UTF_8);
        byte[] dotBytes = new byte[]{(byte) '.'};

        mac.update(timestampBytes);
        mac.update(dotBytes);
        if (rawBody != null && rawBody.length > 0) {
            mac.update(rawBody);
        }

        return mac.doFinal();
    }

    /**
     * 十六进制字符串转字节数组。
     * 常量时间比对义务：无直接比对操作。
     * 原始体引用生命周期：无原始体引用。
     * 最坏情况规范化扫描时间上界：O(n)，n 为字符串长度。
     * 线程安全：无状态，线程安全。
     */
    private byte[] hexToBytes(String hex) {
        int len = hex.length();
        if (len % 2 != 0) {
            throw new IllegalArgumentException("Odd length hex string");
        }

        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            int high = Character.digit(hex.charAt(i), 16);
            int low = Character.digit(hex.charAt(i + 1), 16);
            if (high == -1 || low == -1) {
                throw new IllegalArgumentException("Invalid hex character");
            }
            data[i / 2] = (byte) ((high << 4) + low);
        }
        return data;
    }
}
