package com.devtools.pwdpolicy.test;

import com.devtools.pwdpolicy.*;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PwdPolicyServiceBoundaryTest {

    @Test
    void testEntropyCalculation() {
        String pureLower = "abcdefghij";
        double entropy1 = EntropyCalculator.calculateEntropy(pureLower);
        Set<CharClass> classes1 = EntropyCalculator.detectCharClasses(pureLower);
        assertEquals(1, classes1.size());
        assertTrue(classes1.contains(CharClass.LOWERCASE));
        assertTrue(entropy1 > 0);

        String mixed = "Abc123!@";
        double entropy2 = EntropyCalculator.calculateEntropy(mixed);
        Set<CharClass> classes2 = EntropyCalculator.detectCharClasses(mixed);
        assertEquals(4, classes2.size());
        assertTrue(entropy2 > entropy1);
    }

    @Test
    void testUnicodeValidation() {
        String valid = "NormalPassword123";
        assertFalse(UnicodeValidator.hasIllegalUnicode(valid));

        String invalidHighOnly = "test" + "\uD800";
        assertTrue(UnicodeValidator.hasIllegalUnicode(invalidHighOnly));

        String invalidLowOnly = "test" + "\uDC00";
        assertTrue(UnicodeValidator.hasIllegalUnicode(invalidLowOnly));

        String nonChar = "test" + "\uFFFF";
        assertTrue(UnicodeValidator.hasIllegalUnicode(nonChar));

        String validSurrogate = "test" + "\uD83D" + "\uDE00";
        assertFalse(UnicodeValidator.hasIllegalUnicode(validSurrogate));
    }

    @Test
    void testWeakPasswordSet() {
        Set<String> words = Set.of("weak", "test", "pass");
        WeakPasswordSet set = new WeakPasswordSet("test-set", words, 100);

        assertTrue(set.contains("weak"));
        assertTrue(set.contains("test"));
        assertFalse(set.contains("strong"));
        assertEquals(3, set.size());
    }

    @Test
    void testWeakPasswordSetExceedsMaxEntries() {
        Set<String> words = Set.of("a", "b", "c");
        assertThrows(IllegalArgumentException.class,
                () -> new WeakPasswordSet("test", words, 2));
    }

    @Test
    void testPolicyBuilder() {
        PasswordPolicy policy = PasswordPolicy.builder("v2.0")
                .minLength(10)
                .maxLength(20)
                .maxBytes(200)
                .requireCharClass(CharClass.UPPERCASE)
                .requireCharClass(CharClass.LOWERCASE)
                .requireCharClass(CharClass.DIGIT)
                .minUniqueCharClasses(3)
                .minEntropyBits(70.0)
                .weakPasswordSet("custom", 50000)
                .maxViolations(5)
                .languageTag("en-US")
                .languageTag("zh-CN")
                .build();

        assertEquals("v2.0", policy.version());
        assertEquals(10, policy.minLength());
        assertEquals(20, policy.maxLength());
        assertEquals(200, policy.maxBytes());
        assertEquals(3, policy.requiredCharClasses().size());
        assertEquals(3, policy.minUniqueCharClasses());
        assertEquals(70.0, policy.minEntropyBits(), 0.01);
        assertEquals("custom", policy.weakPasswordSetName());
        assertEquals(5, policy.maxViolations());
        assertEquals(2, policy.languageTags().size());
    }

    @Test
    void testViolationSeverityOrdering() {
        Violation critical = Violation.of(ViolationType.ENTROPY_BELOW_MIN, "msg1", 2);
        Violation high = Violation.of(ViolationType.MISSING_REQUIRED_CHAR_CLASS, "msg2", 1);
        Violation critical2 = Violation.of(ViolationType.LENGTH_TOO_SHORT, "msg3", 0);

        assertTrue(critical.compareTo(high) < 0);
        assertTrue(high.compareTo(critical) > 0);
        assertEquals(0, critical.type().getSeverity().compareTo(critical2.type().getSeverity()));
    }
}
