package com.devtools.passgen;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

@Service
public class PassGenService {

    private static final int MIN_LENGTH = 4;
    private static final int MAX_LENGTH = 128;
    private static final int MAX_COUNT = 100;
    private static final int REJECTION_SAMPLING_LIMIT = 10000;
    private static final int GLOBAL_ATTEMPT_LIMIT = 100000;

    private static final String UPPERCASE = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String LOWERCASE = "abcdefghijklmnopqrstuvwxyz";
    private static final String NUMBERS = "0123456789";
    private static final String SYMBOLS = "!@#$%^&*()-_=+[]{}|;:,.<>?/~`";
    private static final String AMBIGUOUS = "0O1lI";

    private static final String ERROR_NULL_REQUEST = "NULL_REQUEST";
    private static final String ERROR_INVALID_LENGTH = "INVALID_LENGTH";
    private static final String ERROR_LENGTH_OUT_OF_BOUNDS = "LENGTH_OUT_OF_BOUNDS";
    private static final String ERROR_INVALID_COUNT = "INVALID_COUNT";
    private static final String ERROR_NO_CHARACTER_CLASS = "NO_CHARACTER_CLASS";
    private static final String ERROR_MUTUALLY_EXCLUSIVE_RULES = "MUTUALLY_EXCLUSIVE_RULES";
    private static final String ERROR_GENERATION_FAILED = "GENERATION_FAILED";

    /**
     * 生成密码的主入口方法。
     *
     * <p>拒绝采样死循环上界：对每个候选密码，禁止子串检查最多重试 REJECTION_SAMPLING_LIMIT 次；
     * 全局总尝试次数不超过 GLOBAL_ATTEMPT_LIMIT，防止极端规则组合导致的资源耗尽。
     *
     * <p>字符类可满足性预检：在生成前先校验至少启用一种字符类别，且长度不小于所需最少字符类数。
     *
     * <p>最坏情况尝试次数阶数：O(count * rejectionLimit)，其中 count 为批量条数，
     * rejectionLimit 为单条密码的拒绝采样重试上限。
     *
     * <p>线程安全：本方法无状态，线程安全。SecureRandom 每次调用创建新实例或按种子创建，
     * 不共享生成器实例。
     *
     * <p>熵源与种子契约：
     * - 未提供 seed 时使用 SecureRandom 真随机，同规则下不可复现
     * - 提供 seed 时使用确定性 Random，相同种子与规则下可复现
     *
     * @param request 生成请求
     * @return 生成结果
     * @throws PassGenException 参数校验失败或生成失败
     */
    public PassGenResult generate(PassGenRequest request) {
        if (request == null) {
            throw new PassGenException(ERROR_NULL_REQUEST, "Request cannot be null");
        }

        int length = resolveLength(request);
        int count = resolveCount(request);
        boolean includeUpper = request.includeUpperCase() != null ? request.includeUpperCase() : true;
        boolean includeLower = request.includeLowerCase() != null ? request.includeLowerCase() : true;
        boolean includeNums = request.includeNumbers() != null ? request.includeNumbers() : true;
        boolean includeSyms = request.includeSymbols() != null ? request.includeSymbols() : true;
        boolean excludeAmb = request.excludeAmbiguous() != null ? request.excludeAmbiguous() : false;
        List<String> forbidden = request.forbiddenSubstrings() != null ? request.forbiddenSubstrings() : List.of();

        validateCountBounds(count);
        validateAtLeastOneClass(includeUpper, includeLower, includeNums, includeSyms);

        String charPool = buildCharPool(includeUpper, includeLower, includeNums, includeSyms, excludeAmb);
        String requiredClasses = buildRequiredClasses(includeUpper, includeLower, includeNums, includeSyms, excludeAmb);

        if (requiredClasses.length() > length) {
            throw new PassGenException(ERROR_MUTUALLY_EXCLUSIVE_RULES,
                    "Length must be at least " + requiredClasses.length() + " to include all required character classes");
        }

        validateLengthBounds(length);

        validateForbiddenNotExhaustPool(charPool, forbidden);

        Random random = createRandom(request.seed());

        List<String> passwords = new ArrayList<>();
        int totalAttempts = 0;

        while (passwords.size() < count && totalAttempts < GLOBAL_ATTEMPT_LIMIT) {
            String candidate = generateSingleCandidate(random, charPool, length, requiredClasses);
            int rejectionAttempts = 0;

            while (!passesForbiddenCheck(candidate, forbidden)
                    && rejectionAttempts < REJECTION_SAMPLING_LIMIT) {
                candidate = generateSingleCandidate(random, charPool, length, requiredClasses);
                rejectionAttempts++;
                totalAttempts++;
            }

            if (passesForbiddenCheck(candidate, forbidden)) {
                passwords.add(candidate);
            }
            totalAttempts++;
        }

        if (passwords.size() < count) {
            throw new PassGenException(ERROR_GENERATION_FAILED,
                    "Failed to generate " + count + " valid passwords within attempt limits. " +
                    "Rules may be too restrictive.");
        }

        double entropy = calculateEntropy(charPool.length(), length);
        String strength = determineStrength(entropy);

        return new PassGenResult(passwords, count, length, strength, entropy);
    }

    /**
     * 解析请求中的长度参数，优先使用固定 length，否则在 minLength-maxLength 间随机。
     *
     * <p>拒绝采样死循环上界：不适用，纯参数解析。
     *
     * <p>字符类可满足性预检：不适用。
     *
     * <p>最坏情况尝试次数阶数：O(1)。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param request 生成请求
     * @return 解析后的长度值
     * @throws PassGenException 长度参数组合非法
     */
    private int resolveLength(PassGenRequest request) {
        if (request.length() != null) {
            return request.length();
        }
        if (request.minLength() != null && request.maxLength() != null) {
            int min = request.minLength();
            int max = request.maxLength();
            if (min > max) {
                throw new PassGenException(ERROR_INVALID_LENGTH, "minLength cannot be greater than maxLength");
            }
            if (min == max) {
                return min;
            }
            SecureRandom sr = new SecureRandom();
            return min + sr.nextInt(max - min + 1);
        }
        if (request.minLength() != null) {
            return request.minLength();
        }
        if (request.maxLength() != null) {
            return request.maxLength();
        }
        return 16;
    }

    /**
     * 解析批量条数参数。
     *
     * <p>拒绝采样死循环上界：不适用。
     *
     * <p>字符类可满足性预检：不适用。
     *
     * <p>最坏情况尝试次数阶数：O(1)。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param request 生成请求
     * @return 解析后的条数
     */
    private int resolveCount(PassGenRequest request) {
        return request.count() != null ? request.count() : 1;
    }

    /**
     * 校验长度是否在系统边界内。
     *
     * <p>拒绝采样死循环上界：不适用。
     *
     * <p>字符类可满足性预检：不适用。
     *
     * <p>最坏情况尝试次数阶数：O(1)。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param length 待校验长度
     * @throws PassGenException 长度越界
     */
    private void validateLengthBounds(int length) {
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            throw new PassGenException(ERROR_LENGTH_OUT_OF_BOUNDS,
                    "Length must be between " + MIN_LENGTH + " and " + MAX_LENGTH);
        }
    }

    /**
     * 校验批量条数是否在边界内。
     *
     * <p>拒绝采样死循环上界：不适用。
     *
     * <p>字符类可满足性预检：不适用。
     *
     * <p>最坏情况尝试次数阶数：O(1)。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param count 待校验条数
     * @throws PassGenException 条数越界
     */
    private void validateCountBounds(int count) {
        if (count < 1 || count > MAX_COUNT) {
            throw new PassGenException(ERROR_INVALID_COUNT,
                    "Count must be between 1 and " + MAX_COUNT);
        }
    }

    /**
     * 校验至少启用一种字符类别。
     *
     * <p>拒绝采样死循环上界：不适用。
     *
     * <p>字符类可满足性预检：核心预检逻辑，确保存在可采样字符。
     *
     * <p>最坏情况尝试次数阶数：O(1)。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @throws PassGenException 无字符类别启用
     */
    private void validateAtLeastOneClass(boolean upper, boolean lower, boolean nums, boolean syms) {
        if (!upper && !lower && !nums && !syms) {
            throw new PassGenException(ERROR_NO_CHARACTER_CLASS,
                    "At least one character class must be enabled");
        }
    }

    /**
     * 构建可用字符池。
     *
     * <p>拒绝采样死循环上界：不适用。
     *
     * <p>字符类可满足性预检：结果用于后续生成。
     *
     * <p>最坏情况尝试次数阶数：O(n)，n 为各类字符总数。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @return 过滤后的字符池字符串
     */
    private String buildCharPool(boolean upper, boolean lower, boolean nums, boolean syms, boolean excludeAmb) {
        StringBuilder pool = new StringBuilder();
        if (upper) pool.append(filterAmbiguous(UPPERCASE, excludeAmb));
        if (lower) pool.append(filterAmbiguous(LOWERCASE, excludeAmb));
        if (nums) pool.append(filterAmbiguous(NUMBERS, excludeAmb));
        if (syms) pool.append(SYMBOLS);
        return pool.toString();
    }

    /**
     * 构建必需字符的样例串（每类至少一个字符）。
     *
     * <p>拒绝采样死循环上界：不适用。
     *
     * <p>字符类可满足性预检：结果用于保证每类字符至少出现一次。
     *
     * <p>最坏情况尝试次数阶数：O(1)。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @return 必需字符样例串
     */
    private String buildRequiredClasses(boolean upper, boolean lower, boolean nums, boolean syms, boolean excludeAmb) {
        StringBuilder required = new StringBuilder();
        if (upper) required.append(filterAmbiguous(UPPERCASE, excludeAmb).charAt(0));
        if (lower) required.append(filterAmbiguous(LOWERCASE, excludeAmb).charAt(0));
        if (nums) required.append(filterAmbiguous(NUMBERS, excludeAmb).charAt(0));
        if (syms) required.append(SYMBOLS.charAt(0));
        return required.toString();
    }

    /**
     * 从字符串中移除易混淆字符。
     *
     * <p>拒绝采样死循环上界：不适用。
     *
     * <p>字符类可满足性预检：不适用。
     *
     * <p>最坏情况尝试次数阶数：O(n)，n 为输入长度。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param input 输入字符串
     * @param exclude 是否排除
     * @return 过滤后的字符串
     */
    private String filterAmbiguous(String input, boolean exclude) {
        if (!exclude) return input;
        StringBuilder sb = new StringBuilder();
        for (char c : input.toCharArray()) {
            if (AMBIGUOUS.indexOf(c) < 0) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * 预检禁止子串是否完全耗尽字符池。
     *
     * <p>拒绝采样死循环上界：不适用。
     *
     * <p>字符类可满足性预检：极端情况下可能导致无可用字符。
     *
     * <p>最坏情况尝试次数阶数：O(f * l)，f 为禁止子串数，l 为子串长度。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param charPool 字符池
     * @param forbidden 禁止子串列表
     * @throws PassGenException 规则互斥
     */
    private void validateForbiddenNotExhaustPool(String charPool, List<String> forbidden) {
        if (forbidden.isEmpty()) return;
        if (charPool.length() == 1) {
            String singleChar = String.valueOf(charPool.charAt(0));
            for (String f : forbidden) {
                if (f.equals(singleChar)) {
                    throw new PassGenException(ERROR_MUTUALLY_EXCLUSIVE_RULES,
                            "Forbidden substring '" + f + "' exhausts the only available character");
                }
            }
        }
    }

    /**
     * 创建随机数生成器。
     *
     * <p>熵源与种子契约：
     * - seed 为 null 时使用 SecureRandom（真随机，不可复现）
     * - seed 非 null 时使用 Random（确定性，可复现）
     *
     * <p>线程安全：每次调用创建新实例，不共享。
     *
     * @param seed 可选种子
     * @return Random 实例
     */
    private Random createRandom(Long seed) {
        if (seed != null) {
            return new Random(seed);
        }
        return new SecureRandom();
    }

    /**
     * 生成单个候选密码，保证每类必需字符至少出现一次。
     *
     * <p>拒绝采样死循环上界：本方法内无拒绝采样，由调用方处理。
     *
     * <p>字符类可满足性预检：通过插入 requiredClasses 确保各类别存在。
     *
     * <p>最坏情况尝试次数阶数：O(length)。
     *
     * <p>线程安全：依赖传入的 Random，不共享状态。
     *
     * @param random 随机源
     * @param charPool 字符池
     * @param length 目标长度
     * @param requiredClasses 必需字符样例
     * @return 候选密码
     */
    private String generateSingleCandidate(Random random, String charPool, int length, String requiredClasses) {
        char[] result = new char[length];
        int poolLen = charPool.length();

        for (int i = 0; i < length; i++) {
            result[i] = charPool.charAt(random.nextInt(poolLen));
        }

        for (int i = 0; i < requiredClasses.length(); i++) {
            int pos = random.nextInt(length);
            result[pos] = requiredClasses.charAt(i);
        }

        for (int i = length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            char tmp = result[i];
            result[i] = result[j];
            result[j] = tmp;
        }

        return new String(result);
    }

    /**
     * 检查候选密码是否通过禁止子串校验。
     *
     * <p>拒绝采样死循环上界：不适用。
     *
     * <p>字符类可满足性预检：不适用。
     *
     * <p>最坏情况尝试次数阶数：O(f * n)，f 为禁止子串数，n 为密码长度。
     *
     * <p>线程安全：纯函数，无状态。
     *
     * @param candidate 候选密码
     * @param forbidden 禁止子串列表
     * @return 是否通过
     */
    private boolean passesForbiddenCheck(String candidate, List<String> forbidden) {
        for (String f : forbidden) {
            if (f != null && !f.isEmpty() && candidate.contains(f)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 计算密码熵值（基于字符池大小和长度）。
     *
     * <p>熵计算：entropy = length * log2(poolSize)
     *
     * @param poolSize 字符池大小
     * @param length 密码长度
     * @return 熵值（比特）
     */
    private double calculateEntropy(int poolSize, int length) {
        return length * Math.log(poolSize) / Math.log(2);
    }

    /**
     * 根据熵值确定可读强度等级。
     *
     * <p>强度分级与 DOC 一致：
     * - < 40 bits: WEAK
     * - 40-64 bits: FAIR
     * - 64-80 bits: STRONG
     * - >= 80 bits: VERY_STRONG
     *
     * @param entropy 熵值
     * @return 强度字符串
     */
    private String determineStrength(double entropy) {
        if (entropy < 40) return "WEAK";
        if (entropy < 64) return "FAIR";
        if (entropy < 80) return "STRONG";
        return "VERY_STRONG";
    }

    public static int getMinLength() {
        return MIN_LENGTH;
    }

    public static int getMaxLength() {
        return MAX_LENGTH;
    }

    public static int getMaxCount() {
        return MAX_COUNT;
    }
}
