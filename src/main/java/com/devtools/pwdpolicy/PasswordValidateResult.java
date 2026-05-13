package com.devtools.pwdpolicy;

import java.util.List;

public record PasswordValidateResult(
        boolean passed,
        String policyVersion,
        double entropyBits,
        int charLength,
        int byteLength,
        List<Violation> violations
) {

    public static PasswordValidateResult pass(String policyVersion, double entropyBits, int charLength, int byteLength) {
        return new PasswordValidateResult(true, policyVersion, entropyBits, charLength, byteLength, List.of());
    }

    public static PasswordValidateResult fail(String policyVersion, double entropyBits, int charLength, int byteLength, List<Violation> violations) {
        return new PasswordValidateResult(false, policyVersion, entropyBits, charLength, byteLength, violations);
    }
}
