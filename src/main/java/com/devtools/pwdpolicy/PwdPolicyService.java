package com.devtools.pwdpolicy;

import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class PwdPolicyService {

    private static final String DEFAULT_POLICY_VERSION = "v1.0";
    private static final String WEAK_SET_NAME = "builtin";

    private final PasswordPolicyService coreService = new PasswordPolicyService();

    /**
     * 初始化默认策略和内置弱口令集合。
     *
     * <p>线程安全：在 @PostConstruct 中初始化，单例模式下安全。
     */
    @PostConstruct
    public void init() {
        PasswordPolicy defaultPolicy = PasswordPolicy.builder(DEFAULT_POLICY_VERSION)
                .minLength(8)
                .maxLength(128)
                .maxBytes(512)
                .minUniqueCharClasses(3)
                .minEntropyBits(60.0)
                .weakPasswordSet(WEAK_SET_NAME, 100000)
                .maxViolations(10)
                .build();
        coreService.registerPolicy(defaultPolicy);

        Set<String> builtinWeak = Set.of(
                "password", "Password", "PASSWORD",
                "123456", "12345678", "123456789",
                "qwerty", "Qwerty", "QWERTY",
                "abc123", "Abc123",
                "admin", "Admin", "ADMIN",
                "letmein", "LetMeIn",
                "welcome", "Welcome",
                "monkey", "dragon", "master",
                "login", "princess", "sunshine",
                "qwerty123", "Password1", "password123",
                "iloveyou", "trustno1", "starwars",
                "football", "baseball", "soccer",
                "hockey", "golfer", "tennis"
        );
        WeakPasswordSet weakSet = new WeakPasswordSet(WEAK_SET_NAME, builtinWeak, 100000);
        coreService.registerWeakPasswordSet(weakSet);
    }

    /**
     * 验证密码。
     *
     * <p>熵估算假设：使用字符类检测模型，见 PasswordPolicyService.validate()。
     *
     * <p>线程安全：核心服务只读快照，线程安全。
     *
     * @param request 验证请求
     * @return 验证结果
     */
    public PasswordValidateResult validate(PasswordValidateRequest request) {
        return coreService.validate(request);
    }

    public boolean hasPolicy(String version) {
        return coreService.hasPolicy(version);
    }

    public Set<String> getRegisteredPolicyVersions() {
        return coreService.getRegisteredPolicyVersions();
    }

    public static String getDefaultPolicyVersion() {
        return DEFAULT_POLICY_VERSION;
    }
}
