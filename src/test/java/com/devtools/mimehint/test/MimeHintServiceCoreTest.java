package com.devtools.mimehint.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.mimehint.MimeHintRequest;
import com.devtools.mimehint.MimeHintResult;
import com.devtools.mimehint.MimeHintService;
import com.devtools.mimehint.MimeTypeRegistry;

class MimeHintServiceCoreTest {

    private MimeHintService service;

    @BeforeEach
    void setUp() {
        service = new MimeHintService();
    }

    @Test
    void testExtensionToMime_SingleMatch() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                Arrays.asList("html"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintResult result = service.query(request);

        assertNotNull(result);
        assertEquals("1.0.0", result.tableVersion());
        assertEquals(1, result.totalKeys());
        assertEquals(1, result.matchedCount());
        assertEquals(0, result.unknownCount());
        assertEquals(1, result.results().size());

        MimeHintResult.KeyResult keyResult = result.results().get(0);
        assertTrue(keyResult.found());
        assertNotNull(keyResult.values());
        assertEquals("text/html", keyResult.primaryValue());
    }

    @Test
    void testExtensionToMime_WithLeadingDot() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                Arrays.asList(".html", ".PDF"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintResult result = service.query(request);

        assertEquals(2, result.totalKeys());
        assertEquals(2, result.matchedCount());
        assertEquals("text/html", result.results().get(0).primaryValue());
        assertEquals("application/pdf", result.results().get(1).primaryValue());
    }

    @Test
    void testMimeToExtension_SingleMatch() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.MIME_TO_EXTENSION,
                Arrays.asList("application/json"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintResult result = service.query(request);

        assertNotNull(result);
        assertEquals(1, result.totalKeys());
        assertEquals(1, result.matchedCount());
        assertEquals("json", result.results().get(0).primaryValue());
    }

    @Test
    void testMimeToExtension_WithParameters() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.MIME_TO_EXTENSION,
                Arrays.asList("text/html; charset=utf-8", "TEXT/HTML"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintResult result = service.query(request);

        assertEquals(2, result.matchedCount());
        assertEquals("htm", result.results().get(0).primaryValue());
        assertEquals("htm", result.results().get(1).primaryValue());
    }

    @Test
    void testAmbiguity_ExtensionToMime() {
        assertTrue(MimeTypeRegistry.isExtensionAmbiguous("jpg"));
        assertFalse(MimeTypeRegistry.isExtensionAmbiguous("html"));
    }

    @Test
    void testAmbiguity_MimeToExtension() {
        assertTrue(MimeTypeRegistry.isMimeAmbiguous("text/plain", true));
        assertFalse(MimeTypeRegistry.isMimeAmbiguous("application/pdf", true));
    }

    @Test
    void testUnknownExtension() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                Arrays.asList("xyz123unknown", "html"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintResult result = service.query(request);

        assertEquals(2, result.totalKeys());
        assertEquals(1, result.matchedCount());
        assertEquals(1, result.unknownCount());

        assertFalse(result.results().get(0).found());
        assertEquals("Unknown extension", result.results().get(0).unknownReason());
        assertTrue(result.results().get(1).found());
    }

    @Test
    void testUnknownMimeType() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.MIME_TO_EXTENSION,
                Arrays.asList("application/unknown-type"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintResult result = service.query(request);

        assertEquals(0, result.matchedCount());
        assertEquals(1, result.unknownCount());
        assertFalse(result.results().get(0).found());
    }

    @Test
    void testEmptyKeyList() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                Arrays.asList(),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintResult result = service.query(request);

        assertEquals(0, result.totalKeys());
        assertEquals(0, result.matchedCount());
        assertEquals(0, result.unknownCount());
        assertTrue(result.results().isEmpty());
    }

    @Test
    void testNullKeyInList() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                Arrays.asList("html", null, "", "  ", "css"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintResult result = service.query(request);

        assertEquals(5, result.totalKeys());
        assertEquals(2, result.matchedCount());
        assertEquals(3, result.unknownCount());

        assertTrue(result.results().get(0).found());
        assertFalse(result.results().get(1).found());
        assertFalse(result.results().get(2).found());
        assertFalse(result.results().get(3).found());
        assertTrue(result.results().get(4).found());
    }

    @Test
    void testNormalizeExtension() {
        assertEquals("html", MimeTypeRegistry.normalizeExtension("HTML"));
        assertEquals("html", MimeTypeRegistry.normalizeExtension(".html"));
        assertEquals("html", MimeTypeRegistry.normalizeExtension(" .HTML "));
        assertNull(MimeTypeRegistry.normalizeExtension(""));
        assertNull(MimeTypeRegistry.normalizeExtension("."));
        assertNull(MimeTypeRegistry.normalizeExtension("   "));
    }

    @Test
    void testNormalizeMimeType() {
        assertEquals("text/html", MimeTypeRegistry.normalizeMimeType("TEXT/HTML", true));
        assertEquals("text/html", MimeTypeRegistry.normalizeMimeType("text/html; charset=utf-8", true));
        assertEquals("text/html", MimeTypeRegistry.normalizeMimeType(" text/html ", true));
        assertEquals("text/html; charset=utf-8",
                MimeTypeRegistry.normalizeMimeType("text/html; charset=utf-8", false));
    }

    @Test
    void testOutputDeterminism() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                Arrays.asList("html", "jpg", "png", "unknown123"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintResult result1 = service.query(request);
        MimeHintResult result2 = service.query(request);

        assertEquals(result1.tableVersion(), result2.tableVersion());
        assertEquals(result1.totalKeys(), result2.totalKeys());
        assertEquals(result1.matchedCount(), result2.matchedCount());
        assertEquals(result1.unknownCount(), result2.unknownCount());
        assertEquals(result1.results().size(), result2.results().size());

        for (int i = 0; i < result1.results().size(); i++) {
            MimeHintResult.KeyResult r1 = result1.results().get(i);
            MimeHintResult.KeyResult r2 = result2.results().get(i);
            assertEquals(r1.found(), r2.found());
            assertEquals(r1.primaryValue(), r2.primaryValue());
            assertEquals(r1.values(), r2.values());
        }
    }
}
