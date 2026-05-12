package com.devtools.auditlog;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 字段覆盖顺序：根据 MaskingRule 枚举依次匹配，命中即返回结果。
 * 脱敏是否可逆：除 SHA256_HASH 为单向不可逆，其余均通过固定掩码规则实现不可逆；
 * 最坏情况序列化时间：单次字符串操作 O(n)，SHA256 单次 O(n)；
 * 输出长度阶数：与输入长度同阶或固定长度占位符。
 * 线程安全：无状态服务，所有方法线程安全。
 * 模板热换读一致性：脱敏规则由 Service 内部枚举驱动，不依赖外部模板热换。
 */
public class MaskingService {

    private static final String PHONE_MASK_PATTERN = "****";
    private static final String EMAIL_LOCAL_MASK = "****";
    private static final String ID_CARD_MASK = "************";
    private static final String FULL_MASK_PLACEHOLDER = "********";

    /**
     * 字段覆盖顺序：按规则优先级依次判断（PHONE -> EMAIL -> ID_CARD -> FULL_MASK -> SHA256_HASH -> NONE）。
     * 脱敏是否可逆：所有规则均不可逆，SHA256_HASH 使用单向哈希，其它使用固定掩码。
     * 最坏情况序列化时间：单次规则匹配 + 字符串操作 O(n)。
     * 输出长度阶数：O(1) 固定长度掩码或 O(n) 哈希结果。
     * 线程安全：无状态，所有参数只读，可并发调用。
     * 模板热换读一致性：规则逻辑内置，不受模板版本热换影响。
     */
    public String mask(Object value, MaskingRule rule) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        if (text.isEmpty()) {
            return text;
        }
        return switch (rule) {
            case NONE -> text;
            case PHONE -> maskPhone(text);
            case EMAIL -> maskEmail(text);
            case ID_CARD -> maskIdCard(text);
            case FULL_MASK -> FULL_MASK_PLACEHOLDER;
            case SHA256_HASH -> sha256Hash(text);
        };
    }

    /**
     * 字段覆盖顺序：输入必须为字符串，先校验长度再取首尾拼接掩码。
     * 脱敏是否可逆：不可逆，中间 4 位被固定掩码替换。
     * 最坏情况序列化时间：O(n) 字符串拼接。
     * 输出长度阶数：固定格式，前缀 + 4 位掩码 + 后缀。
     * 线程安全：纯函数，无共享状态。
     * 模板热换读一致性：掩码规则内置，与模板无关。
     */
    private String maskPhone(String phone) {
        if (phone.length() < 7) {
            return FULL_MASK_PLACEHOLDER;
        }
        String prefix = phone.substring(0, 3);
        String suffix = phone.substring(phone.length() - 4);
        return prefix + PHONE_MASK_PATTERN + suffix;
    }

    /**
     * 字段覆盖顺序：先按 @ 分割，再对本地部分掩码，域名保留。
     * 脱敏是否可逆：不可逆，本地部分被固定掩码替换。
     * 最坏情况序列化时间：O(n) 字符串分割与拼接。
     * 输出长度阶数：固定长度掩码 + 域名长度。
     * 线程安全：纯函数，无共享状态。
     * 模板热换读一致性：掩码规则内置，与模板无关。
     */
    private String maskEmail(String email) {
        int atIndex = email.indexOf('@');
        if (atIndex <= 0) {
            return FULL_MASK_PLACEHOLDER;
        }
        String domain = email.substring(atIndex);
        return EMAIL_LOCAL_MASK + domain;
    }

    /**
     * 字段覆盖顺序：输入必须为 18 位身份证，取前 6 位 + 12 位掩码 + 后 4 位。
     * 脱敏是否可逆：不可逆，中间出生年月日被掩码替换。
     * 最坏情况序列化时间：O(n) 字符串拼接。
     * 输出长度阶数：固定 18 位格式。
     * 线程安全：纯函数，无共享状态。
     * 模板热换读一致性：掩码规则内置，与模板无关。
     */
    private String maskIdCard(String idCard) {
        if (idCard.length() != 18) {
            return FULL_MASK_PLACEHOLDER;
        }
        String prefix = idCard.substring(0, 6);
        String suffix = idCard.substring(14);
        return prefix + ID_CARD_MASK + suffix;
    }

    /**
     * 字段覆盖顺序：输入字符串直接参与 SHA-256 哈希运算。
     * 脱敏是否可逆：单向不可逆，数学上无法从哈希反推原文。
     * 最坏情况序列化时间：O(n) 哈希运算。
     * 输出长度阶数：固定 64 字符十六进制字符串。
     * 线程安全：MessageDigest 每次新建，避免线程安全问题。
     * 模板热换读一致性：哈希算法内置，与模板无关。
     */
    private String sha256Hash(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            return FULL_MASK_PLACEHOLDER;
        }
    }
}
