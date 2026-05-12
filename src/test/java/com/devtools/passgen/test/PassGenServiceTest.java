package com.devtools.passgen.test;

import com.devtools.passgen.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PassGenServiceTest {

    private final PassGenService service = new PassGenService();

    @Test
    void testGenerateDefaultSuccess() {
        PassGenRequest request = PassGenRequest.withAllDefaults();
        PassGenResult result = service.generate(request);

        assertNotNull(result);
        assertNotNull(result.passwords());
        assertEquals(1, result.count());
        assertEquals(16, result.length());
        assertEquals(1, result.passwords().size());
        assertEquals(16, result.passwords().get(0).length());
        assertNotNull(result.strength());
        assertTrue(result.entropyBits() > 0);
    }

    @Test
    void testGenerateWithSeedDeterministic() {
        PassGenRequest request1 = new PassGenRequest(
                20, null, null,
                true, true, true, true,
                false, null,
                1, 12345L
        );
        PassGenRequest request2 = new PassGenRequest(
                20, null, null,
                true, true, true, true,
                false, null,
                1, 12345L
        );

        PassGenResult result1 = service.generate(request1);
        PassGenResult result2 = service.generate(request2);

        assertEquals(result1.passwords().get(0), result2.passwords().get(0));
    }

    @Test
    void testGenerateBatchCount() {
        PassGenRequest request = new PassGenRequest(
                16, null, null,
                true, true, true, true,
                false, null,
                5, null
        );

        PassGenResult result = service.generate(request);

        assertEquals(5, result.count());
        assertEquals(5, result.passwords().size());
        for (String pwd : result.passwords()) {
            assertEquals(16, pwd.length());
        }
    }

    @Test
    void testGenerateAllCharacterClasses() {
        PassGenRequest request = new PassGenRequest(
                20, null, null,
                true, true, true, true,
                false, null,
                1, 999L
        );

        PassGenResult result = service.generate(request);
        String pwd = result.passwords().get(0);

        assertTrue(hasUpperCase(pwd));
        assertTrue(hasLowerCase(pwd));
        assertTrue(hasDigit(pwd));
        assertTrue(hasSymbol(pwd));
    }

    @Test
    void testGenerateExcludeAmbiguous() {
        PassGenRequest request = new PassGenRequest(
                30, null, null,
                true, true, true, false,
                true, null,
                10, 777L
        );

        PassGenResult result = service.generate(request);
        for (String pwd : result.passwords()) {
            assertFalse(pwd.contains("0"));
            assertFalse(pwd.contains("O"));
            assertFalse(pwd.contains("1"));
            assertFalse(pwd.contains("l"));
            assertFalse(pwd.contains("I"));
        }
    }

    @Test
    void testGenerateWithForbiddenSubstrings() {
        PassGenRequest request = new PassGenRequest(
                12, null, null,
                true, true, false, false,
                false, List.of("abc", "xyz", "ABC"),
                5, 42L
        );

        PassGenResult result = service.generate(request);
        for (String pwd : result.passwords()) {
            assertFalse(pwd.contains("abc"));
            assertFalse(pwd.contains("xyz"));
            assertFalse(pwd.contains("ABC"));
        }
    }

    @Test
    void testNullRequestThrowsException() {
        PassGenException ex = assertThrows(PassGenException.class, () -> service.generate(null));
        assertEquals("NULL_REQUEST", ex.getErrorCode());
    }

    @Test
    void testNoCharacterClassThrowsException() {
        PassGenRequest request = new PassGenRequest(
                16, null, null,
                false, false, false, false,
                false, null,
                1, null
        );

        PassGenException ex = assertThrows(PassGenException.class, () -> service.generate(request));
        assertEquals("NO_CHARACTER_CLASS", ex.getErrorCode());
    }

    @Test
    void testLengthTooSmallThrowsException() {
        PassGenRequest request = new PassGenRequest(
                3, null, null,
                false, true, false, false,
                false, null,
                1, null
        );

        PassGenException ex = assertThrows(PassGenException.class, () -> service.generate(request));
        assertEquals("LENGTH_OUT_OF_BOUNDS", ex.getErrorCode());
    }

    @Test
    void testLengthTooLargeThrowsException() {
        PassGenRequest request = PassGenRequest.withDefaults(200);

        PassGenException ex = assertThrows(PassGenException.class, () -> service.generate(request));
        assertEquals("LENGTH_OUT_OF_BOUNDS", ex.getErrorCode());
    }

    @Test
    void testCountExceedMaxThrowsException() {
        PassGenRequest request = new PassGenRequest(
                16, null, null,
                true, true, true, true,
                false, null,
                200, null
        );

        PassGenException ex = assertThrows(PassGenException.class, () -> service.generate(request));
        assertEquals("INVALID_COUNT", ex.getErrorCode());
    }

    @Test
    void testMutuallyExclusiveLengthAndClassesThrowsException() {
        PassGenRequest request = new PassGenRequest(
                3, null, null,
                true, true, true, true,
                false, null,
                1, null
        );

        PassGenException ex = assertThrows(PassGenException.class, () -> service.generate(request));
        assertEquals("MUTUALLY_EXCLUSIVE_RULES", ex.getErrorCode());
    }

    @Test
    void testMinLengthGreaterThanMaxThrowsException() {
        PassGenRequest request = new PassGenRequest(
                null, 20, 10,
                true, true, true, true,
                false, null,
                1, null
        );

        PassGenException ex = assertThrows(PassGenException.class, () -> service.generate(request));
        assertEquals("INVALID_LENGTH", ex.getErrorCode());
    }

    @Test
    void testStrengthCalculationWeak() {
        PassGenRequest request = new PassGenRequest(
                4, null, null,
                false, true, false, false,
                false, null,
                1, null
        );

        PassGenResult result = service.generate(request);
        assertEquals("WEAK", result.strength());
    }

    @Test
    void testStrengthCalculationVeryStrong() {
        PassGenRequest request = new PassGenRequest(
                32, null, null,
                true, true, true, true,
                false, null,
                1, null
        );

        PassGenResult result = service.generate(request);
        assertEquals("VERY_STRONG", result.strength());
    }

    private boolean hasUpperCase(String s) {
        for (char c : s.toCharArray()) {
            if (Character.isUpperCase(c)) return true;
        }
        return false;
    }

    private boolean hasLowerCase(String s) {
        for (char c : s.toCharArray()) {
            if (Character.isLowerCase(c)) return true;
        }
        return false;
    }

    private boolean hasDigit(String s) {
        for (char c : s.toCharArray()) {
            if (Character.isDigit(c)) return true;
        }
        return false;
    }

    private boolean hasSymbol(String s) {
        String symbols = "!@#$%^&*()-_=+[]{}|;:,.<>?/~`";
        for (char c : s.toCharArray()) {
            if (symbols.indexOf(c) >= 0) return true;
        }
        return false;
    }
}
