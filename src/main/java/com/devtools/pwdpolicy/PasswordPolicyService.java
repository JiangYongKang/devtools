package com.devtools.pwdpolicy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public class PasswordPolicyService {

    private static final String ERROR_CODE_POLICY_UNKNOWN = "POLICY_UNKNOWN";
    private static final String ERROR_CODE_NULL_REQUEST = "NULL_REQUEST";
    private static final String ERROR_CODE_NULL_PASSWORD = "NULL_PASSWORD";

    private final Map<String, PasswordPolicy> policies = new HashMap<>();
    private final Map<String, WeakPasswordSet> weakPasswordSets = new HashMap<>();

    /**
     * 注册密码策略。
     *
     * <p>线程安全：使用 synchronized 保证注册操作原子性。
     * 策略快照：注册后策略不可变。
     *
     * <p>最坏情况字符类扫描时间上界：不适用，纯注册操作 O(1)。
     *
     * @param policy 密码策略
     */
    public synchronized void registerPolicy(PasswordPolicy policy) {
        if (policy == null) {
            throw new PwdPolicyException(ERROR_CODE_NULL_REQUEST, "Policy cannot be null");
        }
        policies.put(policy.version(), policy);
    }

    /**
     * 注册弱口令集合。
     *
     * <p>线程安全：使用 synchronized 保证注册操作原子性。
     *
     * <p>只读策略快照：集合注册后不可变。
     *
     * @param set 弱口令集合
     */
    public synchronized void registerWeakPasswordSet(WeakPasswordSet set) {
        if (set == null) {
            throw new PwdPolicyException(ERROR_CODE_NULL_REQUEST, "Weak password set cannot be null");
        }
        weakPasswordSets.put(set.getName(), set);
    }

    /**
     * 验证密码是否符合指定策略。
     *
     * <p>熵估算假设：基于 EntropyCalculator 的字符类检测模型。
     * 对于每个字符，根据其所属字符类估算信息量为 log2(该类基数)。
     * 总熵 = Σ log2(检测到的字符类基数之和) * 实际长度
     *
     * <p>常量时间比较义务：
     * - 弱口令匹配：WeakPasswordSet 使用哈希后常量时间比较
     * - 历史哈希：HistoryHashComparator 使用 MessageDigest.isEqual() 常量时间比较
     *
     * <p>最坏情况字符类扫描时间上界：
     * - Unicode 检查: O(n)
     * - 长度检查: O(1)
     * - 字符类检测: O(n)
     * - 熵计算: O(n)
     * - 弱口令检查: O(1) 平均
     * - 历史哈希: O(k * n), k 为历史条目数
     *
     * <p>线程安全：只读策略快照，多线程安全读取策略快照安全。
     *
     * <p>相同策略版本与候选口令下违规列表确定：
     * 按固定顺序执行检查：Unicode -> 长度 -> 字符类 -> 熵 -> 弱口令 -> 历史
     * 内部违规排序：严重级别从高到低，同级按出现顺序。
     *
     * @param request 验证请求
     * @return 验证结果
     */
    public PasswordValidateResult validate(PasswordValidateRequest request) {
        if (request == null) {
            throw new PwdPolicyException(ERROR_CODE_NULL_REQUEST, "Request cannot be null");
        }

        PasswordPolicy policy = policies.get(request.policyVersion());
        if (policy == null) {
            throw new PwdPolicyException(ERROR_CODE_POLICY_UNKNOWN,
                    "Unknown policy version: " + request.policyVersion());
        }

        String password = request.candidatePassword();
        if (password == null) {
            throw new PwdPolicyException(ERROR_CODE_NULL_PASSWORD,
                    "Candidate password cannot be null");
        }

        List<Violation> violations = new ArrayList<>();
        int order = 0;

        if (UnicodeValidator.hasIllegalUnicode(password)) {
            violations.add(Violation.of(
                    ViolationType.ILLEGAL_UNICODE,
                    "violation.illegal_unicode",
                    Map.of("details", "Contains illegal Unicode sequences"),
                    order++
            ));
        }

        int charLength = password.length();
        byte[] bytes = password.getBytes(StandardCharsets.UTF_8);
        int byteLength = bytes.length;

        if (charLength < policy.minLength()) {
            violations.add(Violation.of(
                    ViolationType.LENGTH_TOO_SHORT,
                    "violation.length_too_short",
                    Map.of("min", policy.minLength(), "actual", charLength),
                    order++
            ));
        }

        if (charLength > policy.maxLength()) {
            violations.add(Violation.of(
                    ViolationType.LENGTH_TOO_LONG,
                    "violation.length_too_long",
                    Map.of("max", policy.maxLength(), "actual", charLength),
                    order++
            ));
        }

        if (byteLength > policy.maxBytes()) {
            violations.add(Violation.of(
                    ViolationType.BYTES_TOO_LARGE,
                    "violation.bytes_too_large",
                    Map.of("maxBytes", policy.maxBytes(), "actualBytes", byteLength),
                    order++
            ));
        }

        Set<CharClass> detectedClasses = EntropyCalculator.detectCharClasses(password);

        Set<CharClass> requiredClasses = policy.requiredCharClasses();
        if (requiredClasses != null && !requiredClasses.isEmpty()) {
            for (CharClass required : requiredClasses) {
                if (!detectedClasses.contains(required)) {
                    violations.add(Violation.of(
                            ViolationType.MISSING_REQUIRED_CHAR_CLASS,
                            "violation.missing_required_char_class",
                            Map.of("class", required.getCode()),
                            order++
                    ));
                }
            }
        }

        if (policy.minUniqueCharClasses() > 0 && detectedClasses.size() < policy.minUniqueCharClasses()) {
            violations.add(Violation.of(
                    ViolationType.TOO_MANY_SAME_CLASS,
                    "violation.too_many_same_class",
                    Map.of("required", policy.minUniqueCharClasses(), "actual", detectedClasses.size()),
                    order++
            ));
        }

        double entropy = EntropyCalculator.calculateEntropy(password);

        if (policy.minEntropyBits() > 0 && entropy < policy.minEntropyBits()) {
            violations.add(Violation.of(
                    ViolationType.ENTROPY_BELOW_MIN,
                    "violation.entropy_below_min",
                    Map.of("min", policy.minEntropyBits(), "actual", Math.round(entropy * 100.0) / 100.0),
                    order++
            ));
        }

        String weakSetName = policy.weakPasswordSetName();
        if (weakSetName != null) {
            WeakPasswordSet weakSet = weakPasswordSets.get(weakSetName);
            if (weakSet != null && weakSet.contains(password)) {
                violations.add(Violation.of(
                        ViolationType.WEAK_PASSWORD_MATCH,
                        "violation.weak_password_match",
                        Map.of("set", weakSetName),
                        order++
                ));
            }
        }

        List<HistoryHashEntry> history = request.historyHashes();
        if (history != null && !history.isEmpty()) {
            if (HistoryHashComparator.matchesAny(password, history)) {
                violations.add(Violation.of(
                        ViolationType.HISTORY_REPEAT,
                        "violation.history_repeat",
                        order++
                ));
            }
        }

        TreeSet<Violation> sortedViolations = new TreeSet<>();
        int maxViolations = policy.maxViolations();
        for (Violation v : violations) {
            if (sortedViolations.size() >= maxViolations) break;
            sortedViolations.add(v);
        }

        List<Violation> finalViolations = new ArrayList<>(sortedViolations);

        if (finalViolations.isEmpty()) {
            return PasswordValidateResult.pass(policy.version(), entropy, charLength, byteLength);
        } else {
            return PasswordValidateResult.fail(policy.version(), entropy, charLength, byteLength, finalViolations);
        }
    }

    /**
     * 获取已注册的策略版本列表。
     *
     * <p>线程安全：返回不可变视图。
     *
     * @return 策略版本集合
     */
    public Set<String> getRegisteredPolicyVersions() {
        return Collections.unmodifiableSet(policies.keySet());
    }

    /**
     * 检查策略版本是否存在。
     *
     * @param version 策略版本
     * @return 是否存在
     */
    public boolean hasPolicy(String version) {
        return policies.containsKey(version);
    }
}
