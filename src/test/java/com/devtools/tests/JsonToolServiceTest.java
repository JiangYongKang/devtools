package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.service.json.JsonCompressRequest;
import com.devtools.service.json.JsonFormatRequest;
import com.devtools.service.json.JsonSearchRequest;
import com.devtools.service.json.JsonSearchResult;
import com.devtools.service.json.JsonToolException;
import com.devtools.service.json.JsonToolService;

class JsonToolServiceTest {

    private JsonToolService service;

    @BeforeEach
    void setUp() {
        service = new JsonToolService();
    }

    @Test
    void testFormatSimpleObjectWithSpaces() {
        String input = "{\"name\":\"Alice\",\"age\":30}";
        JsonFormatRequest request = new JsonFormatRequest(
                input,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        String result = service.format(request);

        assertTrue(result.contains("\n"));
        assertTrue(result.contains("\"name\": \"Alice\""));
        assertTrue(result.contains("\"age\": 30"));
    }

    @Test
    void testFormatSimpleObjectWithTab() {
        String input = "{\"name\":\"Alice\",\"age\":30}";
        JsonFormatRequest request = new JsonFormatRequest(
                input,
                JsonFormatRequest.IndentType.TAB,
                4,
                false
        );

        String result = service.format(request);

        assertTrue(result.contains("\n"));
        assertTrue(result.contains("\t\"name\""));
    }

    @Test
    void testFormatWithDifferentIndentWidths() {
        String input = "{\"a\":{\"b\":1}}";

        JsonFormatRequest request4 = new JsonFormatRequest(
                input,
                JsonFormatRequest.IndentType.SPACE,
                4,
                false
        );
        String result4 = service.format(request4);
        assertTrue(result4.contains("    \"a\""));

        JsonFormatRequest request1 = new JsonFormatRequest(
                input,
                JsonFormatRequest.IndentType.SPACE,
                1,
                false
        );
        String result1 = service.format(request1);
        assertTrue(result1.contains(" \"a\""));
    }

    @Test
    void testFormatWithSortKeys() {
        String input = "{\"z\":1,\"a\":2,\"m\":3}";
        JsonFormatRequest request = new JsonFormatRequest(
                input,
                JsonFormatRequest.IndentType.SPACE,
                2,
                true
        );

        String result = service.format(request);

        int idxA = result.indexOf("\"a\"");
        int idxM = result.indexOf("\"m\"");
        int idxZ = result.indexOf("\"z\"");

        assertTrue(idxA < idxM);
        assertTrue(idxM < idxZ);
    }

    @Test
    void testFormatWithoutSortKeysPreservesOrder() {
        String input = "{\"z\":1,\"a\":2,\"m\":3}";
        JsonFormatRequest request = new JsonFormatRequest(
                input,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        String result = service.format(request);

        int idxZ = result.indexOf("\"z\"");
        int idxA = result.indexOf("\"a\"");
        int idxM = result.indexOf("\"m\"");

        assertTrue(idxZ < idxA);
        assertTrue(idxA < idxM);
    }

    @Test
    void testFormatNestedStructure() {
        String input = "{\"outer\":{\"inner\":[1,2,{\"deep\":\"value\"}]}}";
        JsonFormatRequest request = new JsonFormatRequest(
                input,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        String result = service.format(request);

        assertTrue(result.contains("\n"));
        assertTrue(result.contains("\"outer\""));
        assertTrue(result.contains("\"inner\""));
        assertTrue(result.contains("\"deep\": \"value\""));
    }

    @Test
    void testFormatStringWithEscapeSequences() {
        String input = "{\"text\":\"hello world foo bar baz\"}";
        JsonFormatRequest request = new JsonFormatRequest(
                input,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        String result = service.format(request);

        assertTrue(result.contains("hello world"));
        assertTrue(result.contains("\"text\": \"hello world foo bar baz\""));
    }

    @Test
    void testCompressRemovesWhitespace() {
        String formatted = "{\n  \"name\": \"Alice\",\n  \"age\": 30\n}";
        JsonCompressRequest request = new JsonCompressRequest(formatted, false);

        String result = service.compress(request);

        assertFalse(result.contains("\n"));
        assertFalse(result.contains(": "));
        assertEquals("{\"name\":\"Alice\",\"age\":30}", result);
    }

    @Test
    void testCompressWithSortKeys() {
        String input = "{\"z\":1,\"a\":2}";
        JsonCompressRequest request = new JsonCompressRequest(input, true);

        String result = service.compress(request);

        assertEquals("{\"a\":2,\"z\":1}", result);
    }

    @Test
    void testCompressEmptyArrayAndObject() {
        String input = "{\"emptyObj\":{},\"emptyArr\":[]}";
        JsonCompressRequest request = new JsonCompressRequest(input, false);

        String result = service.compress(request);

        assertEquals("{\"emptyObj\":{},\"emptyArr\":[]}", result);
    }

    @Test
    void testRoundTripFormatAndCompress() {
        String original = "{\"name\":\"Alice\",\"age\":30,\"active\":true}";

        JsonFormatRequest formatReq = new JsonFormatRequest(
                original,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );
        String formatted = service.format(formatReq);

        JsonCompressRequest compressReq = new JsonCompressRequest(formatted, false);
        String compressed = service.compress(compressReq);

        assertEquals(original, compressed);
    }

    @Test
    void testRoundTripStringEscapes() {
        String original = "{\"msg\":\"say \\\"hi\\\\world\\\"\"}";

        JsonFormatRequest formatReq = new JsonFormatRequest(
                original,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );
        String formatted = service.format(formatReq);

        JsonCompressRequest compressReq = new JsonCompressRequest(formatted, false);
        String compressed = service.compress(compressReq);

        assertEquals(original, compressed);
    }

    @Test
    void testSearchByKeySubstring() {
        String json = "{\"userName\":\"Alice\",\"userId\":123,\"email\":\"alice@test.com\"}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "user",
                JsonSearchRequest.SearchTarget.KEY,
                JsonSearchRequest.MatchMode.SUBSTRING,
                true
        );

        JsonSearchResult result = service.search(request);

        assertEquals(2, result.totalMatches());
        assertTrue(result.nodePaths().contains("$.userName"));
        assertTrue(result.nodePaths().contains("$.userId"));
    }

    @Test
    void testSearchByKeyExact() {
        String json = "{\"name\":\"Alice\",\"userName\":\"Bob\"}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "name",
                JsonSearchRequest.SearchTarget.KEY,
                JsonSearchRequest.MatchMode.EXACT,
                true
        );

        JsonSearchResult result = service.search(request);

        assertEquals(1, result.totalMatches());
        assertTrue(result.nodePaths().contains("$.name"));
        assertFalse(result.nodePaths().contains("$.userName"));
    }

    @Test
    void testSearchByValueSubstring() {
        String json = "{\"a\":\"hello world\",\"b\":\"goodbye\",\"c\":\"hello again\"}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "hello",
                JsonSearchRequest.SearchTarget.VALUE,
                JsonSearchRequest.MatchMode.SUBSTRING,
                true
        );

        JsonSearchResult result = service.search(request);

        assertEquals(2, result.totalMatches());
        assertTrue(result.nodePaths().contains("$.a"));
        assertTrue(result.nodePaths().contains("$.c"));
    }

    @Test
    void testSearchByValueExact() {
        String json = "{\"a\":\"test\",\"b\":\"testing\"}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "test",
                JsonSearchRequest.SearchTarget.VALUE,
                JsonSearchRequest.MatchMode.EXACT,
                true
        );

        JsonSearchResult result = service.search(request);

        assertEquals(1, result.totalMatches());
        assertTrue(result.nodePaths().contains("$.a"));
    }

    @Test
    void testSearchCaseSensitive() {
        String json = "{\"Name\":\"Alice\",\"name\":\"Bob\"}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "Name",
                JsonSearchRequest.SearchTarget.KEY,
                JsonSearchRequest.MatchMode.EXACT,
                true
        );

        JsonSearchResult result = service.search(request);

        assertEquals(1, result.totalMatches());
        assertTrue(result.nodePaths().contains("$.Name"));
    }

    @Test
    void testSearchCaseInsensitive() {
        String json = "{\"Name\":\"Alice\",\"name\":\"Bob\"}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "name",
                JsonSearchRequest.SearchTarget.KEY,
                JsonSearchRequest.MatchMode.EXACT,
                false
        );

        JsonSearchResult result = service.search(request);

        assertEquals(2, result.totalMatches());
        assertTrue(result.nodePaths().contains("$.Name"));
        assertTrue(result.nodePaths().contains("$.name"));
    }

    @Test
    void testSearchInNestedStructure() {
        String json = "{\"outer\":{\"inner\":{\"target\":\"found\"},\"array\":[{\"target\":\"inArray\"}]}}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "target",
                JsonSearchRequest.SearchTarget.KEY,
                JsonSearchRequest.MatchMode.EXACT,
                true
        );

        JsonSearchResult result = service.search(request);

        assertEquals(2, result.totalMatches());
        assertTrue(result.nodePaths().contains("$.outer.inner.target"));
        assertTrue(result.nodePaths().contains("$.outer.array[0].target"));
    }

    @Test
    void testSearchInArrayElements() {
        String json = "{\"items\":[\"apple\",\"banana\",\"cherry\",\"apple pie\"]}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "apple",
                JsonSearchRequest.SearchTarget.VALUE,
                JsonSearchRequest.MatchMode.SUBSTRING,
                true
        );

        JsonSearchResult result = service.search(request);

        assertTrue(result.totalMatches() >= 2);
        assertTrue(result.nodePaths().contains("$.items[0]"));
        assertTrue(result.nodePaths().contains("$.items[3]"));
    }

    @Test
    void testSearchNoMatches() {
        String json = "{\"a\":1,\"b\":2}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "notfound",
                JsonSearchRequest.SearchTarget.KEY,
                JsonSearchRequest.MatchMode.SUBSTRING,
                true
        );

        JsonSearchResult result = service.search(request);

        assertEquals(0, result.totalMatches());
        assertTrue(result.nodePaths().isEmpty());
    }

    @Test
    void testSearchWithSpecialKeyCharacters() {
        String json = "{\"my-key\":1,\"key with space\":2}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "key",
                JsonSearchRequest.SearchTarget.KEY,
                JsonSearchRequest.MatchMode.SUBSTRING,
                true
        );

        JsonSearchResult result = service.search(request);

        assertEquals(2, result.totalMatches());
    }

    @Test
    void testParseErrorInvalidJson() {
        String invalid = "{\"name\":}";
        JsonFormatRequest request = new JsonFormatRequest(
                invalid,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.format(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertNotNull(exception.getNodePath());
    }

    @Test
    void testParseErrorMissingClosingBrace() {
        String invalid = "{\"name\":\"Alice\"";
        JsonCompressRequest request = new JsonCompressRequest(invalid, false);

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.compress(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertTrue(exception.getNodePath().isEmpty() || exception.getNodePath().startsWith("$"));
    }

    @Test
    void testParseErrorInNestedObject() {
        String invalid = "{\"outer\":{\"inner\":\"ok\",\"bad\":,\"good\":1}}";
        JsonFormatRequest request = new JsonFormatRequest(
                invalid,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.format(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertNotNull(exception.getNodePath());
    }

    @Test
    void testParseErrorInArray() {
        String invalid = "{\"items\":[1,2,3,4}";
        JsonSearchRequest request = new JsonSearchRequest(
                invalid,
                "x",
                JsonSearchRequest.SearchTarget.KEY,
                JsonSearchRequest.MatchMode.SUBSTRING,
                true
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.search(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
    }

    @Test
    void testNullInputThrowsException() {
        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.format(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertEquals("", exception.getNodePath());
    }

    @Test
    void testEmptyJsonStringThrowsException() {
        JsonFormatRequest request = new JsonFormatRequest(
                "   ",
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.format(request)
        );

        assertEquals("EMPTY_INPUT", exception.getErrorCode());
        assertEquals("", exception.getNodePath());
    }

    @Test
    void testInvalidIndentWidthTooSmall() {
        JsonFormatRequest request = new JsonFormatRequest(
                "{\"a\":1}",
                JsonFormatRequest.IndentType.SPACE,
                0,
                false
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.format(request)
        );

        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testInvalidIndentWidthTooLarge() {
        JsonFormatRequest request = new JsonFormatRequest(
                "{\"a\":1}",
                JsonFormatRequest.IndentType.SPACE,
                9,
                false
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.format(request)
        );

        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testValidIndentWidthBoundaries() {
        String json = "{\"a\":1}";

        JsonFormatRequest requestMin = new JsonFormatRequest(
                json,
                JsonFormatRequest.IndentType.SPACE,
                1,
                false
        );
        assertDoesNotThrow(() -> service.format(requestMin));

        JsonFormatRequest requestMax = new JsonFormatRequest(
                json,
                JsonFormatRequest.IndentType.SPACE,
                8,
                false
        );
        assertDoesNotThrow(() -> service.format(requestMax));
    }

    @Test
    void testNullIndentTypeThrowsException() {
        JsonFormatRequest request = new JsonFormatRequest(
                "{\"a\":1}",
                null,
                2,
                false
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.format(request)
        );

        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testFormatNullValues() {
        String json = "{\"name\":\"Alice\",\"score\":null,\"active\":true}";
        JsonFormatRequest request = new JsonFormatRequest(
                json,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        String result = service.format(request);

        assertTrue(result.contains("null"));
    }

    @Test
    void testFormatBooleanAndNumbers() {
        String json = "{\"boolTrue\":true,\"boolFalse\":false,\"int\":42,\"float\":3.14,\"neg\":-100}";
        JsonCompressRequest request = new JsonCompressRequest(json, false);

        String result = service.compress(request);

        assertEquals(json, result);
    }

    @Test
    void testFormatUnicodeCharacters() {
        String json = "{\"chinese\":\"中文\",\"emoji\":\"😊\",\"mixed\":\"test中文\"}";
        JsonFormatRequest request = new JsonFormatRequest(
                json,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        String formatted = service.format(request);
        JsonCompressRequest compressReq = new JsonCompressRequest(formatted, false);
        String compressed = service.compress(compressReq);

        assertEquals(json, compressed);
    }

    @Test
    void testFormatArrayOfObjects() {
        String json = "[{\"id\":1,\"name\":\"A\"},{\"id\":2,\"name\":\"B\"}]";
        JsonFormatRequest request = new JsonFormatRequest(
                json,
                JsonFormatRequest.IndentType.SPACE,
                2,
                true
        );

        String result = service.format(request);

        assertTrue(result.contains("\"id\""));
        assertTrue(result.contains("\"name\""));
    }

    @Test
    void testSearchRootIsSimpleValue() {
        String json = "{\"root\":\"hello world\"}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "hello",
                JsonSearchRequest.SearchTarget.VALUE,
                JsonSearchRequest.MatchMode.SUBSTRING,
                true
        );

        JsonSearchResult result = service.search(request);

        assertTrue(result.totalMatches() >= 1);
        assertTrue(result.nodePaths().contains("$.root"));
    }

    @Test
    void testSearchNullQueryThrowsException() {
        JsonSearchRequest request = new JsonSearchRequest(
                "{\"a\":1}",
                null,
                JsonSearchRequest.SearchTarget.KEY,
                JsonSearchRequest.MatchMode.SUBSTRING,
                true
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.search(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testSearchNullTargetThrowsException() {
        JsonSearchRequest request = new JsonSearchRequest(
                "{\"a\":1}",
                "query",
                null,
                JsonSearchRequest.MatchMode.SUBSTRING,
                true
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.search(request)
        );

        assertEquals("INVALID_SEARCH", exception.getErrorCode());
    }

    @Test
    void testSearchNullMatchModeThrowsException() {
        JsonSearchRequest request = new JsonSearchRequest(
                "{\"a\":1}",
                "query",
                JsonSearchRequest.SearchTarget.KEY,
                null,
                true
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.search(request)
        );

        assertEquals("INVALID_SEARCH", exception.getErrorCode());
    }

    @Test
    void testAllEscapeSequenceHandling() {
        String original = "{\"text\":\"back\\\\slash,quote\\\"hi\\\"newline\\nret\\r tab\\tback\\bform\\funicode测试\"}";
        JsonFormatRequest formatReq = new JsonFormatRequest(
                original,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        String formatted = service.format(formatReq);
        JsonCompressRequest compressReq = new JsonCompressRequest(formatted, false);
        String result = service.compress(compressReq);

        assertEquals(original, result);
    }

    @Test
    void testDeeplyNestedStructure() {
        StringBuilder sb = new StringBuilder();
        sb.append("{");
        for (int i = 0; i < 10; i++) {
            sb.append("\"level").append(i).append("\":{");
        }
        sb.append("\"deep\":\"value\"");
        sb.append("}".repeat(10));
        sb.append("}");

        String json = sb.toString();
        JsonFormatRequest request = new JsonFormatRequest(
                json,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        String result = service.format(request);

        assertTrue(result.contains("\"deep\": \"value\""));
    }

    @Test
    void testCompressNullInput() {
        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.compress(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testSearchResultsSorted() {
        String json = "{\"z\":1,\"a\":2,\"m\":3,\"items\":[1,2,3]}";
        JsonSearchRequest request = new JsonSearchRequest(
                json,
                "",
                JsonSearchRequest.SearchTarget.KEY,
                JsonSearchRequest.MatchMode.SUBSTRING,
                true
        );

        JsonSearchResult result = service.search(request);

        assertTrue(result.nodePaths().contains("$.a"));
        assertTrue(result.nodePaths().contains("$.z"));
        assertTrue(result.nodePaths().contains("$.items"));

        int idxA = result.nodePaths().indexOf("$.a");
        int idxZ = result.nodePaths().indexOf("$.z");
        assertTrue(idxA < idxZ);
    }

    @Test
    void testFormatEmptyRootObject() {
        String json = "{}";
        JsonFormatRequest request = new JsonFormatRequest(
                json,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        String result = service.format(request);

        assertEquals("{}", result);
    }

    @Test
    void testFormatEmptyRootArray() {
        String json = "[]";
        JsonFormatRequest request = new JsonFormatRequest(
                json,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        String result = service.format(request);

        assertEquals("[]", result);
    }

    @Test
    void testParseErrorNonJsonString() {
        String invalid = "this is not json";
        JsonFormatRequest request = new JsonFormatRequest(
                invalid,
                JsonFormatRequest.IndentType.SPACE,
                2,
                false
        );

        JsonToolException exception = assertThrows(
                JsonToolException.class,
                () -> service.format(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
    }
}
