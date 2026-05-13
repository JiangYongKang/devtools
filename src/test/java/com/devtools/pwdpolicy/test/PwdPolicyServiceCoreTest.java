package com.devtools.pwdpolicy.test;

import com.devtools.pwdpolicy.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PwdPolicyServiceCoreTest {

    private PasswordPolicyService coreService;

    @BeforeEach
    void setUp() {
        coreService = new PasswordPolicyService();

        PasswordPolicy policy = PasswordPolicy.builder("v1.0")
                .minLength(8)
                .maxLength(128)
                .maxBytes(512)
                .minUniqueCharClasses(3)
                .minEntropyBits(60.0)
                .weakPasswordSet("builtin", 100000)
                .maxViolations(10)
                .build();
        coreService.registerPolicy(policy);

        Set<String> weak = Set.of("password", "123456", "qwerty");
        WeakPasswordSet weakSet = new WeakPasswordSet("builtin", weak, 100000);
        coreService.registerWeakPasswordSet(weakSet);
    }

    @Test
    void testStrongPasswordPasses() {
        String strongPwd = "My$tr0ngP@ssword123!";
        PasswordValidateRequest req = new PasswordValidateRequest(
                "v1.0",
                strongPwd,
                null,
                null
        );

        PasswordValidateResult result = coreService.validate(req);

        assertTrue(result.passed());
        assertTrue(result.entropyBits() > 60.0);
        assertTrue(result.violations().isEmpty());
    }

    @Test
    void testWeakPasswordFails() {
        String weakPwd = "password";
        PasswordValidateRequest req = new PasswordValidateRequest(
                "v1.0",
                weakPwd,
                null,
                null
        );

        PasswordValidateResult result = coreService.validate(req);

        assertFalse(result.passed());
        List<Violation> violations = result.violations();

        boolean hasWeakMatch = violations.stream()
                .anyMatch(v -> v.type() == ViolationType.WEAK_PASSWORD_MATCH);
        assertTrue(hasWeakMatch);

        boolean hasTooFewClasses = violations.stream()
                .anyMatch(v -> v.type() == ViolationType.TOO_MANY_SAME_CLASS);
        assertTrue(hasTooFewClasses);
    }

    @Test
    void testEntropyBelowMinFails() {
        String lowEntropy = "aaaaaaaaaaaa";
        PasswordValidateRequest req = new PasswordValidateRequest(
                "v1.0",
                lowEntropy,
                null,
                null
        );

        PasswordValidateResult result = coreService.validate(req);

        assertFalse(result.passed());
        List<Violation> violations = result.violations();

        boolean hasEntropy = violations.stream()
                .anyMatch(v -> v.type() == ViolationType.ENTROPY_BELOW_MIN);
        assertTrue(hasEntropy);

        boolean hasTooFewClasses = violations.stream()
                .anyMatch(v -> v.type() == ViolationType.TOO_MANY_SAME_CLASS);
        assertTrue(hasTooFewClasses);
    }

    @Test
    void testMultipleViolationsSortedBySeverity() {
        String badPwd = "pass";
        PasswordValidateRequest req = new PasswordValidateRequest(
                "v1.0",
                badPwd,
                null,
                null
        );

        PasswordValidateResult result = coreService.validate(req);
        List<Violation> violations = result.violations();

        assertFalse(result.passed());
        assertTrue(violations.size() > 1);

        Violation first = violations.get(0);
        assertEquals(ViolationSeverity.CRITICAL, first.type().getSeverity());
    }

    @Test
    void testUnknownPolicyThrowsException() {
        PasswordValidateRequest req = new PasswordValidateRequest(
                "v99.unknown",
                "Test@1234",
                null,
                null
        );

        PwdPolicyException ex = assertThrows(PwdPolicyException.class,
                () -> coreService.validate(req));
        assertEquals("POLICY_UNKNOWN", ex.getErrorCode());
    }

    @Test
    void testIllegalUnicodeFails() {
        String invalid = "test" + "\uD800";
        PasswordValidateRequest req = new PasswordValidateRequest(
                "v1.0",
                invalid,
                null,
                null
        );

        PasswordValidateResult result = coreService.validate(req);

        assertFalse(result.passed());
        boolean hasIllegal = result.violations().stream()
                .anyMatch(v -> v.type() == ViolationType.ILLEGAL_UNICODE);
        assertTrue(hasIllegal);
    }

    @Test
    void testHistoryRepeatFails() throws Exception {
        String pwd = "MyHistoryP@ss1!";

        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] hash = md.digest(pwd.getBytes(StandardCharsets.UTF_8));
        String hashB64 = Base64.getEncoder().encodeToString(hash);

        HistoryHashEntry entry = new HistoryHashEntry(
                HistoryHashEntry.ALG_SHA256,
                hashB64,
                null
        );

        PasswordValidateRequest req = new PasswordValidateRequest(
                "v1.0",
                pwd,
                List.of(entry),
                null
        );

        PasswordValidateResult result = coreService.validate(req);

        assertFalse(result.passed());
        boolean hasHistory = result.violations().stream()
                .anyMatch(v -> v.type() == ViolationType.HISTORY_REPEAT);
        assertTrue(hasHistory);
    }
}
