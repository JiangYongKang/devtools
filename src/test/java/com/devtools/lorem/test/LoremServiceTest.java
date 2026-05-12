package com.devtools.lorem.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.devtools.lorem.LoremCountMode;
import com.devtools.lorem.LoremException;
import com.devtools.lorem.LoremLanguage;
import com.devtools.lorem.LoremRequest;
import com.devtools.lorem.LoremResult;
import com.devtools.lorem.LoremService;

class LoremServiceTest {

    private final LoremService loremService = new LoremService();

    @Test
    void testGenerateByParagraphsDefault() {
        LoremRequest request = new LoremRequest(null, null, null, null, null, null, null, null, null, null);
        LoremResult result = loremService.generateByParagraphs(request);

        assertNotNull(result);
        assertEquals(LoremRequest.DEFAULT_PARAGRAPH_COUNT, result.totalParagraphs());
        assertTrue(result.totalChars() > 0);
        assertEquals(LoremLanguage.defaultLanguage(), result.language());
        assertEquals(LoremCountMode.defaultMode(), result.countMode());
        assertNotNull(result.text());
        assertTrue(result.text().length() > 0);
    }

    @Test
    void testGenerateByParagraphsWithSeedDeterministic() {
        long seed = 42L;
        LoremRequest request1 = new LoremRequest(2, null, 100, null, seed, LoremLanguage.ZH, null, null, null, null);
        LoremRequest request2 = new LoremRequest(2, null, 100, null, seed, LoremLanguage.ZH, null, null, null, null);

        LoremResult result1 = loremService.generateByParagraphs(request1);
        LoremResult result2 = loremService.generateByParagraphs(request2);

        assertEquals(result1.text(), result2.text());
        assertEquals(result1.totalChars(), result2.totalChars());
        assertEquals(result1.charsCounted(), result2.charsCounted());
    }

    @Test
    void testGenerateByParagraphsWithTitle() {
        LoremRequest request = new LoremRequest(2, null, 100, null, 1L, LoremLanguage.ZH, null, true, null, null);
        LoremResult result = loremService.generateByParagraphs(request);

        assertNotNull(result);
        assertEquals(2, result.totalParagraphs());
        assertTrue(result.text().length() > 0);
    }

    @Test
    void testGenerateByParagraphsWithEnglish() {
        LoremRequest request = new LoremRequest(1, null, 200, null, 123L, LoremLanguage.EN, LoremCountMode.CHARS_ONLY, null, null, null);
        LoremResult result = loremService.generateByParagraphs(request);

        assertNotNull(result);
        assertEquals(1, result.totalParagraphs());
        assertEquals(LoremLanguage.EN, result.language());
        assertTrue(result.text().matches("^[A-Z].*"));
        assertTrue(result.text().endsWith(".") || result.text().endsWith("!") || result.text().endsWith("?"));
    }

    @Test
    void testGenerateByParagraphsWithSpacesMode() {
        LoremRequest request = new LoremRequest(1, null, 100, null, 1L, LoremLanguage.EN, LoremCountMode.CHARS_WITH_SPACES, null, null, null);
        LoremResult result = loremService.generateByParagraphs(request);

        assertNotNull(result);
        assertEquals(LoremCountMode.CHARS_WITH_SPACES, result.countMode());
    }

    @Test
    void testGenerateByParagraphsInvalidParagraphCount() {
        LoremRequest request = new LoremRequest(0, null, 100, null, null, null, null, null, null, null);

        LoremException exception = assertThrows(LoremException.class, () -> {
            loremService.generateByParagraphs(request);
        });

        assertEquals("INVALID_PARAMETER", exception.getErrorCode());
    }

    @Test
    void testGenerateByParagraphsExceedsLimit() {
        LoremRequest request = new LoremRequest(100, null, 1000, null, null, null, null, null, null, 10000);

        LoremException exception = assertThrows(LoremException.class, () -> {
            loremService.generateByParagraphs(request);
        });

        assertEquals("EXCEEDS_LIMIT", exception.getErrorCode());
    }

    @Test
    void testGenerateByParagraphsMutuallyExclusiveWithTotalChars() {
        LoremRequest request = new LoremRequest(3, 1000, 100, null, null, null, null, null, null, null);

        LoremException exception = assertThrows(LoremException.class, () -> {
            loremService.generateByParagraphs(request);
        });

        assertEquals("MUTUALLY_EXCLUSIVE", exception.getErrorCode());
    }

    @Test
    void testGenerateByTotalCharsDefault() {
        LoremRequest request = new LoremRequest(null, 500, null, null, 1L, null, null, null, null, null);
        LoremResult result = loremService.generateByTotalChars(request);

        assertNotNull(result);
        assertTrue(result.totalParagraphs() >= 1);
        assertTrue(result.charsCounted() >= 10);
        assertEquals(LoremLanguage.defaultLanguage(), result.language());
    }

    @Test
    void testGenerateByTotalCharsDeterministic() {
        long seed = 999L;
        LoremRequest request1 = new LoremRequest(null, 1000, null, null, seed, LoremLanguage.ZH, null, null, null, null);
        LoremRequest request2 = new LoremRequest(null, 1000, null, null, seed, LoremLanguage.ZH, null, null, null, null);

        LoremResult result1 = loremService.generateByTotalChars(request1);
        LoremResult result2 = loremService.generateByTotalChars(request2);

        assertEquals(result1.text(), result2.text());
        assertEquals(result1.totalChars(), result2.totalChars());
    }

    @Test
    void testGenerateByTotalCharsWithEnglish() {
        LoremRequest request = new LoremRequest(null, 300, null, null, 42L, LoremLanguage.EN, LoremCountMode.CHARS_ONLY, null, null, null);
        LoremResult result = loremService.generateByTotalChars(request);

        assertNotNull(result);
        assertEquals(LoremLanguage.EN, result.language());
        assertTrue(result.text().length() > 0);
    }

    @Test
    void testGenerateByTotalCharsInvalidTooSmall() {
        LoremRequest request = new LoremRequest(null, 5, null, null, null, null, null, null, null, null);

        LoremException exception = assertThrows(LoremException.class, () -> {
            loremService.generateByTotalChars(request);
        });

        assertEquals("INVALID_PARAMETER", exception.getErrorCode());
    }

    @Test
    void testGenerateByTotalCharsExceedsLimit() {
        LoremRequest request = new LoremRequest(null, 100000, null, null, null, null, null, null, null, 50000);

        LoremException exception = assertThrows(LoremException.class, () -> {
            loremService.generateByTotalChars(request);
        });

        assertEquals("EXCEEDS_LIMIT", exception.getErrorCode());
    }

    @Test
    void testGenerateByTotalCharsMutuallyExclusiveWithParagraphCount() {
        LoremRequest request = new LoremRequest(3, 1000, null, null, null, null, null, null, null, null);

        LoremException exception = assertThrows(LoremException.class, () -> {
            loremService.generateByTotalChars(request);
        });

        assertEquals("MUTUALLY_EXCLUSIVE", exception.getErrorCode());
    }

    @Test
    void testGenerateByTotalCharsMutuallyExclusiveWithCharsPerParagraph() {
        LoremRequest request = new LoremRequest(null, 1000, 100, null, null, null, null, null, null, null);

        LoremException exception = assertThrows(LoremException.class, () -> {
            loremService.generateByTotalChars(request);
        });

        assertEquals("MUTUALLY_EXCLUSIVE", exception.getErrorCode());
    }

    @Test
    void testVocabSizeValidation() {
        LoremRequest request = new LoremRequest(1, null, 100, 0, null, LoremLanguage.ZH, null, null, null, null);

        LoremException exception = assertThrows(LoremException.class, () -> {
            loremService.generateByParagraphs(request);
        });

        assertEquals("INVALID_PARAMETER", exception.getErrorCode());
    }

    @Test
    void testNullRequest() {
        LoremException exception = assertThrows(LoremException.class, () -> {
            loremService.generateByParagraphs(null);
        });

        assertEquals("INVALID_PARAMETER", exception.getErrorCode());
    }
}
