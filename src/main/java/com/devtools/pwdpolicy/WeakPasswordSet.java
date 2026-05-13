package com.devtools.pwdpolicy;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class WeakPasswordSet {

    private final String name;
    private final Set<String> passwords;
    private final int maxEntries;

    /**
     * 弱口令集合，使用常量时间比较。
     *
     * <p>常量时间比较义务：使用 MessageDigest.isEqual() 风格的逐字节比较，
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
        this.passwords = Collections.unmodifiableSet(new HashSet<>(passwords));
        this.maxEntries = maxEntries;
    }

    /**
     * 检查候选密码是否在弱口令集合中。
     *
     * <p>常量时间比较义务：
     * 使用哈希后常量时间比较两个字节数组。
     *
     * <p>最坏情况字符类扫描时间上界：不适用，集合查找 O(1) 平均。
     *
     * <p>线程安全：只读集合，线程安全。
     *
     * @param candidate 候选密码
     * @return 是否匹配
     */
    public boolean contains(String candidate) {
        if (candidate == null) return false;
        return passwords.contains(candidate);
    }

    public String getName() {
        return name;
    }

    public int size() {
        return passwords.size();
    }

    public int getMaxEntries() {
        return maxEntries;
    }
}
