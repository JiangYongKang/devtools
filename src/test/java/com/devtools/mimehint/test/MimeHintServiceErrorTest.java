package com.devtools.mimehint.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.mimehint.MimeHintException;
import com.devtools.mimehint.MimeHintRequest;
import com.devtools.mimehint.MimeHintService;

class MimeHintServiceErrorTest {

    private MimeHintService service;

    @BeforeEach
    void setUp() {
        service = new MimeHintService();
    }

    @Test
    void testNullRequest() {
        MimeHintException e = assertThrows(MimeHintException.class, () -> service.query(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullDirection() {
        MimeHintRequest request = new MimeHintRequest(
                null,
                List.of("html"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintException e = assertThrows(MimeHintException.class, () -> service.query(request));
        assertEquals("NULL_DIRECTION", e.getErrorCode());
    }

    @Test
    void testNullKeys() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                null,
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintException e = assertThrows(MimeHintException.class, () -> service.query(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testTooManyKeys() {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            keys.add("html");
        }

        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                keys,
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintException e = assertThrows(MimeHintException.class, () -> service.query(request));
        assertEquals("TOO_MANY_KEYS", e.getErrorCode());
    }

    @Test
    void testTooManyKeysWithCustomLimit() {
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            keys.add("html");
        }

        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                keys,
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                10,
                null
        );

        MimeHintException e = assertThrows(MimeHintException.class, () -> service.query(request));
        assertEquals("TOO_MANY_KEYS", e.getErrorCode());
    }

    @Test
    void testKeyTooLong() {
        StringBuilder longKey = new StringBuilder();
        for (int i = 0; i < 257; i++) {
            longKey.append('a');
        }

        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                List.of("html", longKey.toString(), "css"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                null
        );

        MimeHintException e = assertThrows(MimeHintException.class, () -> service.query(request));
        assertEquals("KEY_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testKeyTooLongWithCustomLimit() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                List.of("html", "verylongextensionthatisoverlimit"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                true,
                null,
                10
        );

        MimeHintException e = assertThrows(MimeHintException.class, () -> service.query(request));
        assertEquals("KEY_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testAmbiguityStrategy_ALL() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                List.of("jpg"),
                MimeHintRequest.AmbiguityStrategy.ALL,
                true,
                null,
                null
        );

        assertDoesNotThrow(() -> service.query(request));
    }

    @Test
    void testAmbiguityStrategy_FIRST_ONLY() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.MIME_TO_EXTENSION,
                List.of("text/plain"),
                MimeHintRequest.AmbiguityStrategy.FIRST_ONLY,
                true,
                null,
                null
        );

        assertDoesNotThrow(() -> service.query(request));
    }

    @Test
    void testStripParametersFalse() {
        MimeHintRequest request = new MimeHintRequest(
                MimeHintRequest.QueryDirection.MIME_TO_EXTENSION,
                List.of("text/html"),
                MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY,
                false,
                null,
                null
        );

        assertDoesNotThrow(() -> service.query(request));
    }

    @Test
    void testDefaultLimits() {
        assertEquals(200, MimeHintService.getDefaultMaxKeyCount());
        assertEquals(256, MimeHintService.getDefaultMaxKeyLength());
        assertEquals("1.0.0", MimeHintService.getTableVersion());
    }
}
