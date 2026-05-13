package com.devtools.pwdpolicy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;

public class HistoryHashComparator {

    private static final String ERROR_CODE_INVALID_ALGORITHM = "INVALID_HASH_ALGORITHM";
    private static final String ERROR_CODE_INVALID_FORMAT = "INVALID_HASH_FORMAT";

    /**
     * 比较候选密码与历史哈希条目。
     *
     * <p>历史哈希存储格式契约（与 DOC 对齐）：
     * - hashAlgorithm: SHA-256, SHA-512, PBKDF2（当前支持前两种）
     * - hashValue: Base64 编码的哈希值
     * - salt: Base64 编码的盐值（可为 null 表示无盐）
     *
     * <p>比较语义：
     * hash(candidate + salt) == hashValue（常量时间比较）
     *
     * <p>常量时间比较义务：使用 MessageDigest.isEqual() 进行逐字节比较，
     * 防止时序攻击。
     *
     * <p>最坏情况字符类扫描时间上界：不适用，哈希计算为 O(n)。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param candidate 候选密码
     * @param entry 历史哈希条目
     * @return 是否匹配
     */
    public static boolean matches(String candidate, HistoryHashEntry entry) {
        if (candidate == null || entry == null) return false;

        String hashValue = entry.hashValue();
        String salt = entry.salt();
        String algorithm = entry.hashAlgorithm();

        if (hashValue == null) return false;

        byte[] expectedHash;
        try {
            expectedHash = Base64.getDecoder().decode(hashValue);
        } catch (IllegalArgumentException e) {
            throw new PwdPolicyException(ERROR_CODE_INVALID_FORMAT,
                    "Invalid Base64 hash value");
        }

        byte[] saltBytes = new byte[0];
        if (salt != null && !salt.isEmpty()) {
            try {
                saltBytes = Base64.getDecoder().decode(salt);
            } catch (IllegalArgumentException e) {
                throw new PwdPolicyException(ERROR_CODE_INVALID_FORMAT,
                        "Invalid Base64 salt value");
            }
        }

        String jdkAlg = switch (algorithm) {
            case HistoryHashEntry.ALG_SHA256 -> "SHA-256";
            case HistoryHashEntry.ALG_SHA512 -> "SHA-512";
            default -> throw new PwdPolicyException(ERROR_CODE_INVALID_ALGORITHM,
                    "Unsupported hash algorithm: " + algorithm);
        };

        try {
            MessageDigest md = MessageDigest.getInstance(jdkAlg);

            byte[] candidateBytes = candidate.getBytes(StandardCharsets.UTF_8);
            byte[] combined = new byte[candidateBytes.length + saltBytes.length];
            System.arraycopy(candidateBytes, 0, combined, 0, candidateBytes.length);
            System.arraycopy(saltBytes, 0, combined, candidateBytes.length, saltBytes.length);

            byte[] actualHash = md.digest(combined);

            return MessageDigest.isEqual(expectedHash, actualHash);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new PwdPolicyException(ERROR_CODE_INVALID_ALGORITHM,
                    "Algorithm not available: " + jdkAlg, e);
        }
    }

    /**
     * 检查候选密码是否匹配任一历史哈希。
     *
     * <p>常量时间比较义务：逐个比较，每个比较都使用常量时间。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param candidate 候选密码
     * @param history 历史哈希列表
     * @return 是否匹配任一
     */
    public static boolean matchesAny(String candidate, java.util.List<HistoryHashEntry> history) {
        if (history == null || history.isEmpty()) return false;
        for (HistoryHashEntry entry : history) {
            if (matches(candidate, entry)) {
                return true;
            }
        }
        return false;
    }
}
