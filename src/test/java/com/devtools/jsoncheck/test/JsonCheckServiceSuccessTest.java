package com.devtools.jsoncheck.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.devtools.jsoncheck.JsonCheckRequest;
import com.devtools.jsoncheck.JsonCheckResult;
import com.devtools.jsoncheck.JsonCheckService;

class JsonCheckServiceSuccessTest {

    private final JsonCheckService service = new JsonCheckService();

    @Test
    void testValidObject() {
        String json = "{\"name\":\"test\",\"value\":123}";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
        assertEquals("OBJECT", result.structureType());
        assertEquals(json.length(), result.characterCount());
        assertTrue(result.nestingDepth() >= 1);
    }

    @Test
    void testValidArray() {
        String json = "[1, 2, \"three\", true, null]";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
        assertEquals("ARRAY", result.structureType());
    }

    @Test
    void testValidPrimitiveString() {
        String json = "\"hello world\"";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
        assertEquals("PRIMITIVE", result.structureType());
    }

    @Test
    void testValidPrimitiveNumber() {
        String json = "-123.45e-6";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
    }

    @Test
    void testValidBooleanTrue() {
        String json = "true";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
    }

    @Test
    void testValidBooleanFalse() {
        String json = "false";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
    }

    @Test
    void testValidNull() {
        String json = "null";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
    }

    @Test
    void testValidEmptyObject() {
        String json = "{}";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
        assertEquals("OBJECT", result.structureType());
    }

    @Test
    void testValidEmptyArray() {
        String json = "[]";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
        assertEquals("ARRAY", result.structureType());
    }

    @Test
    void testValidWithWhitespace() {
        String json = "  {  \"key\"  :  123  }  ";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
    }

    @Test
    void testValidNestedStructure() {
        String json = "{\"outer\":{\"inner\":[1,{\"deep\":true}]}}";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
        assertTrue(result.nestingDepth() >= 3);
    }

    @Test
    void testValidStringEscapes() {
        String json = "{\"text\":\"line1\\nline2\\twith\\ttab\",\"unicode\":\"\\u0041\"}";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
    }

    @Test
    void testValidNumberZero() {
        String json = "0";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
    }

    @Test
    void testValidNumberWithFraction() {
        String json = "123.456";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
    }

    @Test
    void testValidNumberWithExponent() {
        String json = "123E+10";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
    }

    @Test
    void testValidMultilineJson() {
        String json = "{\n  \"name\": \"test\",\n  \"value\": 123\n}";
        JsonCheckResult result = service.check(new JsonCheckRequest(json, null, null, null));
        assertTrue(result.valid());
    }

    @Test
    void testDefaultConstants() {
        assertEquals(512000, JsonCheckService.getDefaultMaxLength());
        assertEquals(100, JsonCheckService.getDefaultMaxDepth());
        assertEquals(40, JsonCheckService.getDefaultSnippetRadius());
    }

    @Test
    void testDeterministicOutput() {
        String json = "{\"a\":1,\"b\":[2,3,{\"c\":4}]}";

        JsonCheckResult r1 = service.check(new JsonCheckRequest(json, null, null, null));
        JsonCheckResult r2 = service.check(new JsonCheckRequest(json, null, null, null));
        JsonCheckResult r3 = service.check(new JsonCheckRequest(json, null, null, null));

        assertEquals(r1.characterCount(), r2.characterCount());
        assertEquals(r1.byteCount(), r2.byteCount());
        assertEquals(r1.nestingDepth(), r2.nestingDepth());
        assertEquals(r1.structureType(), r2.structureType());

        assertEquals(r2.characterCount(), r3.characterCount());
        assertEquals(r2.nestingDepth(), r3.nestingDepth());
    }
}
