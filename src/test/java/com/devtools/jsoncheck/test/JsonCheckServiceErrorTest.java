package com.devtools.jsoncheck.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.jsoncheck.JsonCheckException;
import com.devtools.jsoncheck.JsonCheckRequest;
import com.devtools.jsoncheck.JsonCheckService;

class JsonCheckServiceErrorTest {

    private final JsonCheckService service = new JsonCheckService();

    @Test
    void testNullRequest() {
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullJsonText() {
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(null, null, null, null)));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testEmptyJsonText() {
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest("", null, null, null)));
        assertEquals("EMPTY_INPUT", e.getErrorCode());
        assertEquals(1, e.getLineNumber());
        assertEquals(1, e.getColumnNumber());
        assertEquals(0L, e.getOffset());
    }

    @Test
    void testMissingQuoteForKey() {
        String json = "{key:\"value\"}";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("SYNTAX_ERROR", e.getErrorCode());
        assertEquals(1, e.getLineNumber());
        assertEquals(2, e.getColumnNumber());
    }

    @Test
    void testMissingQuoteForStringValue() {
        String json = "{\"key\":value}";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("SYNTAX_ERROR", e.getErrorCode());
        assertEquals(1, e.getLineNumber());
    }

    @Test
    void testTrailingCommaInObject() {
        String json = "{\"a\":1,\"b\":2,}";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("TRAILING_COMMA", e.getErrorCode());
    }

    @Test
    void testTrailingCommaInArray() {
        String json = "[1,2,3,]";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("TRAILING_COMMA", e.getErrorCode());
    }

    @Test
    void testUnterminatedString() {
        String json = "{\"text\":\"hello";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("UNTERMINATED_STRING", e.getErrorCode());
    }

    @Test
    void testInvalidEscape() {
        String json = "{\"text\":\"\\x41\"}";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("INVALID_ESCAPE", e.getErrorCode());
    }

    @Test
    void testInvalidNumberLeadingZero() {
        String json = "0123";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("INVALID_NUMBER", e.getErrorCode());
    }

    @Test
    void testInputTooLong() {
        String json = "\"" + "a".repeat(100) + "\"";

        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, 50, null, null)));
        assertEquals("INPUT_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testDepthExceeded() {
        int maxDepth = 5;
        String json = "{\"a\":".repeat(maxDepth + 1) + "1" + "}".repeat(maxDepth + 1);

        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, maxDepth, null)));
        assertEquals("DEPTH_EXCEEDED", e.getErrorCode());
    }

    @Test
    void testIncompleteObject() {
        String json = "{\"a\":1";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("SYNTAX_ERROR", e.getErrorCode());
    }

    @Test
    void testIncompleteArray() {
        String json = "[1,2";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("SYNTAX_ERROR", e.getErrorCode());
    }

    @Test
    void testExtraContentAfterValue() {
        String json = "{} extra";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("EXTRA_CONTENT", e.getErrorCode());
    }

    @Test
    void testInvalidLiteral() {
        String json = "tru";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals("SYNTAX_ERROR", e.getErrorCode());
    }

    @Test
    void testErrorSnippetContainsContext() {
        String json = "{\"key\": this is invalid}";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertNotNull(e.getOffendingSnippet());
        assertFalse(e.getOffendingSnippet().isEmpty());
    }

    @Test
    void testErrorLocationLineNumber() {
        String json = "{\n  \"a\": 1,\n  \"b\": 2,\n  \"c\":\n}";
        JsonCheckException e = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        assertEquals(5, e.getLineNumber());
    }

    @Test
    void testDeterministicErrorLocation() {
        String json = "{\"a\":1,\"b\":{\"c\":2,}}";

        JsonCheckException e1 = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        JsonCheckException e2 = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));
        JsonCheckException e3 = assertThrows(JsonCheckException.class, () -> service.check(new JsonCheckRequest(json, null, null, null)));

        assertEquals(e1.getErrorCode(), e2.getErrorCode());
        assertEquals(e1.getLineNumber(), e2.getLineNumber());
        assertEquals(e1.getColumnNumber(), e2.getColumnNumber());
        assertEquals(e1.getOffset(), e2.getOffset());

        assertEquals(e2.getErrorCode(), e3.getErrorCode());
        assertEquals(e2.getLineNumber(), e3.getLineNumber());
        assertEquals(e2.getColumnNumber(), e3.getColumnNumber());
    }
}
