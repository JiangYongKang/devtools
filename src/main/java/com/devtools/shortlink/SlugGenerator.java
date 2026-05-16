package com.devtools.shortlink;

import java.security.SecureRandom;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

public class SlugGenerator {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_ALPHABET = "INVALID_ALPHABET";
    private static final String ERROR_CODE_INVALID_LENGTH = "INVALID_LENGTH";

    private final String alphabet;
    private final int minLength;
    private final SecureRandom random;
    private final AtomicLong counter;

    /**
     * 构造 Slug 生成器。
     *
     * <p>序列单调性假设：使用计数器 + 随机扰动的混合策略，
     * 非严格单调序列以降低可枚举性风险。
     *
     * <p>可枚举性风险与缓解：
     * <ul>
     *   <li>纯顺序 slug 易被穷举遍历，混合 SecureRandom 生成。</li>
     *   <li>最小长度约束保证搜索空间下界。</li>
     *   <li>调用方需配合碰撞重试和保留词检查。</li>
     * </ul>
     *
     * <p>线程安全：SecureRandom 和 AtomicLong 均为线程安全，本类可并发调用。
     *
     * @param alphabet 字母表字符串
     * @param minLength 最小 slug 长度
     */
    public SlugGenerator(String alphabet, int minLength) {
        this(alphabet, minLength, new SecureRandom(), new AtomicLong(0));
    }

    public SlugGenerator(String alphabet, int minLength, SecureRandom random, AtomicLong counter) {
        if (alphabet == null) {
            throw new ShortLinkException(ERROR_CODE_NULL_INPUT, "Alphabet cannot be null");
        }
        if (alphabet.length() < 2) {
            throw new ShortLinkException(ERROR_CODE_INVALID_ALPHABET,
                    "Alphabet must contain at least 2 characters");
        }
        if (minLength < 1) {
            throw new ShortLinkException(ERROR_CODE_INVALID_LENGTH,
                    "Min length must be at least 1");
        }
        if (minLength > ShortLinkConfig.MAX_SLUG_LENGTH) {
            throw new ShortLinkException(ERROR_CODE_INVALID_LENGTH,
                    "Min length cannot exceed MAX_SLUG_LENGTH: " + ShortLinkConfig.MAX_SLUG_LENGTH);
        }
        this.alphabet = alphabet;
        this.minLength = minLength;
        this.random = Objects.requireNonNull(random);
        this.counter = Objects.requireNonNull(counter);
    }

    /**
     * 生成下一个 slug。
     *
     * <p>重试上界：本方法无内部重试，重试逻辑由调用方控制；
     * 调用方应在碰撞检测失败后循环调用本方法，次数不超过配置上界。
     *
     * <p>时钟单调性假设：不依赖系统时钟，使用内部计数器；
     * 多实例部署时需使用分布式序列替代本地计数器。
     *
     * <p>条件写入失败补偿：本方法仅负责生成，补偿语义由存储层实现；
     * 写入失败后调用方应决定是否重新生成或报错。
     *
     * @return 生成的 slug
     */
    public String generate() {
        long seq = counter.incrementAndGet();
        int length = determineLength(seq);
        return encodeWithRandom(seq, length);
    }

    /**
     * 生成随机 slug（无顺序保证）。
     *
     * <p>重试上界：调用方负责重试，本方法每次生成独立随机值。
     *
     * <p>时钟单调性假设：不依赖时钟，纯 SecureRandom 生成。
     *
     * <p>条件写入失败补偿：调用方循环重试或放弃。
     *
     * @return 随机生成的 slug
     */
    public String generateRandom() {
        return generateRandom(minLength);
    }

    public String generateRandom(int length) {
        if (length < minLength || length > ShortLinkConfig.MAX_SLUG_LENGTH) {
            throw new ShortLinkException(ERROR_CODE_INVALID_LENGTH,
                    "Length must be between " + minLength + " and " + ShortLinkConfig.MAX_SLUG_LENGTH);
        }
        StringBuilder sb = new StringBuilder(length);
        int alphabetLen = alphabet.length();
        for (int i = 0; i < length; i++) {
            int idx = random.nextInt(alphabetLen);
            sb.append(alphabet.charAt(idx));
        }
        return sb.toString();
    }

    private int determineLength(long seq) {
        int alphabetLen = alphabet.length();
        int length = minLength;
        long capacity = (long) Math.pow(alphabetLen, length);
        while (seq > capacity && length < ShortLinkConfig.MAX_SLUG_LENGTH) {
            length++;
            capacity = (long) Math.pow(alphabetLen, length);
        }
        return length;
    }

    private String encodeWithRandom(long seq, int length) {
        int alphabetLen = alphabet.length();
        char[] chars = new char[length];
        long remaining = seq;

        for (int i = length - 1; i >= 0; i--) {
            if (remaining > 0) {
                int idx = (int) (remaining % alphabetLen);
                chars[i] = alphabet.charAt(idx);
                remaining = remaining / alphabetLen;
            } else {
                int randomIdx = random.nextInt(alphabetLen);
                chars[i] = alphabet.charAt(randomIdx);
            }
        }

        return new String(chars);
    }

    /**
     * 校验 slug 格式是否符合字母表约束。
     *
     * <p>可枚举性风险：无效格式的 slug 直接拒绝，不进入后续处理。
     */
    public boolean isValidFormat(String slug) {
        if (slug == null || slug.isEmpty()) {
            return false;
        }
        if (slug.length() > ShortLinkConfig.MAX_SLUG_LENGTH) {
            return false;
        }
        for (int i = 0; i < slug.length(); i++) {
            if (alphabet.indexOf(slug.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }

    public String getAlphabet() {
        return alphabet;
    }

    public int getMinLength() {
        return minLength;
    }

    public long getCounter() {
        return counter.get();
    }
}
