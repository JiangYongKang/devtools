package com.devtools.pwdpolicy;

import java.util.List;
import java.util.Set;

public record PasswordPolicy(
        String version,
        int minLength,
        int maxLength,
        int maxBytes,
        Set<CharClass> requiredCharClasses,
        int minUniqueCharClasses,
        double minEntropyBits,
        String weakPasswordSetName,
        int weakPasswordSetMaxEntries,
        int maxViolations,
        List<String> languageTags
) {

    public static final int DEFAULT_MAX_VIOLATIONS = 10;
    public static final int DEFAULT_MAX_BYTES = 512;

    public PasswordPolicy {
        if (maxViolations <= 0) maxViolations = DEFAULT_MAX_VIOLATIONS;
        if (maxBytes <= 0) maxBytes = DEFAULT_MAX_BYTES;
    }

    public static PasswordPolicyBuilder builder(String version) {
        return new PasswordPolicyBuilder(version);
    }
}
