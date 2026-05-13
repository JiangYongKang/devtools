package com.devtools.pwdpolicy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class WeakPasswordSet {

    private static final String HASH_ALG = "SHA-256";

    private final String name;
    private final Set<String> passwordHashes;
    private final int maxEntries;

    /**
     * 弱口令集合，使用常量时间比较。
     *
     * <p>常量时间比较义务：存储 SHA-256 哈希值，
     * 比较时计算候选密码的哈希后使用 MessageDigest.isEqual() 常量时间比较。
     * 防止时序攻击。
     *
     * <p>线程安全：只读快照，创建后不可变，线程安全。
     *
     * @param name 集合名称
     * @param passwords 口令集合
     * @param maxEntries 最大条目数
     */
    public WeakPasswordSet(String name, Set<String> passwords, int maxEntries) {
        this.name = name;
        if (passwords == null || passwords.size() > maxEntries) {
            throw new IllegalArgumentException("Weak password set exceeds max entries");
        }
        this.passwordHashes = Collections.unmodifiableSet(hashAll(passwords));
        this.maxEntries = maxEntries;
    }

    private Set<String> hashAll(Set<String> passwords) {
        Set<String> hashes = new HashSet<>();
        for (String pwd : passwords) {
            if (pwd != null) {
                hashes.add(hashPassword(pwd));
            }
        }
        return hashes;
    }

    private String hashPassword(String password) {
        try {
            MessageDigest md = MessageDigest.getInstance(HASH_ALG);
            byte[] hash = md.digest(password.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(hash);
        } catch (Exception e) {
            throw new PwdPolicyException("HASH_ERROR", "Failed to hash password", e);
        }
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b & 0xff));
        }
        return sb.toString();
    }

    /**
     * 检查候选密码是否在弱口令集合中。
     *
     * <p>常量时间比较义务：
     * 使用 SHA-256 哈希后，对哈希字节数组使用 MessageDigest.isEqual() 逐字节比较，
     * 防止时序攻击。
     *
     * <p>最坏情况字符类扫描时间上界：不适用，集合查找 O(n) 最坏，但使用常量时间比较。
     *
     * <p>线程安全：只读集合，线程安全。
     *
     * @param candidate 候选密码
     * @return 是否匹配
     */
    public boolean contains(String candidate) {
        if (candidate == null) return false;
        String candidateHash = hashPassword(candidate);

        for (String storedHash : passwordHashes) {
            if (constantTimeEquals(storedHash, candidateHash)) {
                return true;
            }
        }
        return false;
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        byte[] bytesA = a.getBytes(StandardCharsets.UTF_8);
        byte[] bytesB = b.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(bytesA, bytesB);
    }

    public String getName() {
        return name;
    }

    public int size() {
        return passwordHashes.size();
    }

    public int getMaxEntries() {
        return maxEntries;
    }
}
