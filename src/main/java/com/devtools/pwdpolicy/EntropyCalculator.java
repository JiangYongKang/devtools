package com.devtools.pwdpolicy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;

public class EntropyCalculator {

    private static final double LOG2 = Math.log(2);

    /**
     * 计算候选密码的熵值。
     *
     * <p>熵估算假设：基于字符类检测模型。
     * 对于每个字符，根据其所属字符类估算信息量为 log2(该类基数)。
     * 总熵 = Σ log2(检测到的字符类基数之和) * 实际长度
     *
     * <p>字符类检测：
     * - 大写字母: 26
     * - 小写字母: 26
     * - 数字: 10
     * - 符号: 30
     *
     * <p>最坏情况字符类扫描时间上界：O(n)，n 为密码字符长度。
     *
     * <p>线程安全：纯函数，无状态，线程安全。
     *
     * @param password 候选密码
     * @return 熵值（比特）
     */
    public static double calculateEntropy(String password) {
        if (password == null || password.isEmpty()) {
            return 0.0;
        }

        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSymbol = false;

        int len = password.length();
        for (int i = 0; i < len; i++) {
            char c = password.charAt(i);
            if (Character.isUpperCase(c)) {
                hasUpper = true;
            } else if (Character.isLowerCase(c)) {
                hasLower = true;
            } else if (Character.isDigit(c)) {
                hasDigit = true;
            } else {
                hasSymbol = true;
            }
        }

        int poolSize = 0;
        if (hasUpper) poolSize += CharClass.UPPERCASE.getCardinality();
        if (hasLower) poolSize += CharClass.LOWERCASE.getCardinality();
        if (hasDigit) poolSize += CharClass.DIGIT.getCardinality();
        if (hasSymbol) poolSize += CharClass.SYMBOL.getCardinality();

        if (poolSize == 0) {
            poolSize = CharClass.ASCII_PRINTABLE.getCardinality();
        }

        return len * Math.log(poolSize) / LOG2;
    }

    /**
     * 检测密码包含的字符类集合。
     *
     * <p>最坏情况字符类扫描时间上界：O(n)，n 为密码字符长度。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param password 候选密码
     * @return 字符类集合
     */
    public static java.util.Set<CharClass> detectCharClasses(String password) {
        java.util.Set<CharClass> classes = new java.util.HashSet<>();
        if (password == null) return classes;

        int len = password.length();
        for (int i = 0; i < len; i++) {
            char c = password.charAt(i);
            if (Character.isUpperCase(c)) {
                classes.add(CharClass.UPPERCASE);
            } else if (Character.isLowerCase(c)) {
                classes.add(CharClass.LOWERCASE);
            } else if (Character.isDigit(c)) {
                classes.add(CharClass.DIGIT);
            } else {
                classes.add(CharClass.SYMBOL);
            }
        }
        return classes;
    }
}
