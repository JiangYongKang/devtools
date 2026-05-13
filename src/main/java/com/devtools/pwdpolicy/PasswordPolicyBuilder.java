package com.devtools.pwdpolicy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PasswordPolicyBuilder {

    private final String version;
    private int minLength;
    private int maxLength = Integer.MAX_VALUE;
    private int maxBytes = PasswordPolicy.DEFAULT_MAX_BYTES;
    private final Set<CharClass> requiredCharClasses = new HashSet<>();
    private int minUniqueCharClasses;
    private double minEntropyBits;
    private String weakPasswordSetName;
    private int weakPasswordSetMaxEntries = 100000;
    private int maxViolations = PasswordPolicy.DEFAULT_MAX_VIOLATIONS;
    private final List<String> languageTags = new ArrayList<>();

    public PasswordPolicyBuilder(String version) {
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("Version cannot be blank");
        }
        this.version = version;
    }

    public PasswordPolicyBuilder minLength(int minLength) {
        this.minLength = minLength;
        return this;
    }

    public PasswordPolicyBuilder maxLength(int maxLength) {
        this.maxLength = maxLength;
        return this;
    }

    public PasswordPolicyBuilder maxBytes(int maxBytes) {
        this.maxBytes = maxBytes;
        return this;
    }

    public PasswordPolicyBuilder requireCharClass(CharClass cls) {
        if (cls != null) {
            this.requiredCharClasses.add(cls);
        }
        return this;
    }

    public PasswordPolicyBuilder minUniqueCharClasses(int minUniqueCharClasses) {
        this.minUniqueCharClasses = minUniqueCharClasses;
        return this;
    }

    public PasswordPolicyBuilder minEntropyBits(double minEntropyBits) {
        this.minEntropyBits = minEntropyBits;
        return this;
    }

    public PasswordPolicyBuilder weakPasswordSet(String setName, int maxEntries) {
        this.weakPasswordSetName = setName;
        this.weakPasswordSetMaxEntries = maxEntries;
        return this;
    }

    public PasswordPolicyBuilder maxViolations(int maxViolations) {
        this.maxViolations = maxViolations;
        return this;
    }

    public PasswordPolicyBuilder languageTag(String tag) {
        if (tag != null && !tag.isBlank()) {
            this.languageTags.add(tag);
        }
        return this;
    }

    public PasswordPolicy build() {
        return new PasswordPolicy(
                version,
                minLength,
                maxLength,
                maxBytes,
                Set.copyOf(requiredCharClasses),
                minUniqueCharClasses,
                minEntropyBits,
                weakPasswordSetName,
                weakPasswordSetMaxEntries,
                maxViolations,
                List.copyOf(languageTags)
        );
    }
}
