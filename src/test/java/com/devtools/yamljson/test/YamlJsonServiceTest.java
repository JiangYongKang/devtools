package com.devtools.yamljson.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.yamljson.ConvertResult;
import com.devtools.yamljson.IndentStyle;
import com.devtools.yamljson.InlineStyle;
import com.devtools.yamljson.JsonToYamlRequest;
import com.devtools.yamljson.KeyOrder;
import com.devtools.yamljson.QuoteStyle;
import com.devtools.yamljson.YamlJsonException;
import com.devtools.yamljson.YamlJsonService;
import com.devtools.yamljson.YamlToJsonRequest;

class YamlJsonServiceTest {

    private YamlJsonService service;

    @BeforeEach
    void setUp() {
        service = new YamlJsonService();
    }

    @Test
    void testJsonToYamlBasicConversion() {
        String json = "{\"name\":\"Alice\",\"age\":30,\"active\":true,\"scores\":[95,87,92],\"address\":{\"city\":\"Beijing\",\"street\":\"Main St\"}}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        ConvertResult result = service.convertJsonToYaml(request);

        assertNotNull(result);
        assertTrue(result.output().contains("name: Alice"));
        assertTrue(result.output().contains("age: 30"));
        assertTrue(result.output().contains("active: true"));
        assertTrue(result.output().contains("- 95"));
        assertTrue(result.output().contains("city: Beijing"));
        assertTrue(result.nestingDepth() > 0);
        assertTrue(result.processedBytes() > 0);
    }

    @Test
    void testYamlToJsonBasicConversion() {
        String yaml = """
                name: Alice
                age: 30
                active: true
                scores:
                  - 95
                  - 87
                  - 92
                address:
                  city: Beijing
                  street: Main St
                """;
        YamlToJsonRequest request = new YamlToJsonRequest(
                yaml,
                IndentStyle.SPACE,
                2,
                KeyOrder.RETAIN,
                100
        );

        ConvertResult result = service.convertYamlToJson(request);

        assertNotNull(result);
        assertTrue(result.output().contains("\"name\": \"Alice\""));
        assertTrue(result.output().contains("\"age\": 30"));
        assertTrue(result.output().contains("\"active\": true"));
        assertTrue(result.output().contains("\"scores\""));
        assertTrue(result.output().contains("\"city\": \"Beijing\""));
        assertTrue(result.nestingDepth() > 0);
    }

    @Test
    void testYamlDuplicateKeyThrowsException() {
        String yaml = """
                name: Alice
                age: 30
                name: Bob
                """;
        YamlToJsonRequest request = new YamlToJsonRequest(
                yaml,
                IndentStyle.SPACE,
                2,
                KeyOrder.RETAIN,
                100
        );

        YamlJsonException exception = assertThrows(
                YamlJsonException.class,
                () -> service.convertYamlToJson(request)
        );

        assertEquals("DUPLICATE_KEY", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("name"));
        assertEquals("$.name", exception.getJsonPath());
        assertTrue(exception.getLine() > 0);
        assertTrue(exception.getColumn() > 0);
    }

    @Test
    void testYamlUnsupportedAnchorThrowsException() {
        String yaml = """
                defaults: &defaults
                  adapter: postgres
                development:
                  database: myapp_dev
                """;
        YamlToJsonRequest request = new YamlToJsonRequest(
                yaml,
                IndentStyle.SPACE,
                2,
                KeyOrder.RETAIN,
                100
        );

        YamlJsonException exception = assertThrows(
                YamlJsonException.class,
                () -> service.convertYamlToJson(request)
        );

        assertEquals("UNSUPPORTED_ANCHOR", exception.getErrorCode());
        assertTrue(exception.getLine() > 0);
        assertTrue(exception.getColumn() > 0);
    }

    @Test
    void testYamlUnsupportedAliasThrowsException() {
        String yaml = """
                development:
                  adapter: postgres
                  settings: *defaults
                """;
        YamlToJsonRequest request = new YamlToJsonRequest(
                yaml,
                IndentStyle.SPACE,
                2,
                KeyOrder.RETAIN,
                100
        );

        YamlJsonException exception = assertThrows(
                YamlJsonException.class,
                () -> service.convertYamlToJson(request)
        );

        assertEquals("UNSUPPORTED_ALIAS", exception.getErrorCode());
        assertTrue(exception.getLine() > 0);
        assertTrue(exception.getColumn() > 0);
    }

    @Test
    void testYamlUnsupportedTagThrowsException() {
        String yaml = """
                name: Alice
                birthday: !timestamp 2021-01-01
                """;
        YamlToJsonRequest request = new YamlToJsonRequest(
                yaml,
                IndentStyle.SPACE,
                2,
                KeyOrder.RETAIN,
                100
        );

        YamlJsonException exception = assertThrows(
                YamlJsonException.class,
                () -> service.convertYamlToJson(request)
        );

        assertEquals("UNSUPPORTED_TAG", exception.getErrorCode());
        assertTrue(exception.getLine() > 0);
        assertTrue(exception.getColumn() > 0);
    }

    @Test
    void testYamlUnsupportedMultiDocThrowsException() {
        String yaml = """
                ---
                name: Alice
                ---
                name: Bob
                """;
        YamlToJsonRequest request = new YamlToJsonRequest(
                yaml,
                IndentStyle.SPACE,
                2,
                KeyOrder.RETAIN,
                100
        );

        YamlJsonException exception = assertThrows(
                YamlJsonException.class,
                () -> service.convertYamlToJson(request)
        );

        assertEquals("UNSUPPORTED_MULTIDOC", exception.getErrorCode());
        assertTrue(exception.getLine() > 0);
        assertTrue(exception.getColumn() > 0);
    }

    @Test
    void testNullInputThrowsException() {
        JsonToYamlRequest request = new JsonToYamlRequest(
                null,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        YamlJsonException exception = assertThrows(
                YamlJsonException.class,
                () -> service.convertJsonToYaml(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testEmptyInputThrowsException() {
        JsonToYamlRequest request = new JsonToYamlRequest(
                "   ",
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        YamlJsonException exception = assertThrows(
                YamlJsonException.class,
                () -> service.convertJsonToYaml(request)
        );

        assertEquals("EMPTY_INPUT", exception.getErrorCode());
    }

    @Test
    void testInvalidIndentWidthThrowsException() {
        String json = "{\"name\":\"Alice\"}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.SPACE,
                0,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        YamlJsonException exception = assertThrows(
                YamlJsonException.class,
                () -> service.convertJsonToYaml(request)
        );

        assertEquals("INVALID_INDENT", exception.getErrorCode());
    }

    @Test
    void testNestedDepthExceededThrowsException() {
        String json = "{\"a\":{\"b\":{\"c\":{\"d\":{\"e\":\"deep\"}}}}}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                3
        );

        YamlJsonException exception = assertThrows(
                YamlJsonException.class,
                () -> service.convertJsonToYaml(request)
        );

        assertEquals("NESTING_DEPTH_EXCEEDED", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("5"));
        assertTrue(exception.getMessage().contains("3"));
    }

    @Test
    void testJsonParseErrorWithLocation() {
        String json = "{\"name\":}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        YamlJsonException exception = assertThrows(
                YamlJsonException.class,
                () -> service.convertJsonToYaml(request)
        );

        assertEquals("PARSE_FAILED", exception.getErrorCode());
        assertTrue(exception.getLine() >= 0);
        assertTrue(exception.getColumn() >= 0);
        assertNotNull(exception.getJsonPath());
    }

    @Test
    void testKeyOrderSortJsonToYaml() {
        String json = "{\"z\":1,\"a\":2,\"m\":3}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.SORT,
                100
        );

        ConvertResult result = service.convertJsonToYaml(request);

        int idxA = result.output().indexOf("a: 2");
        int idxM = result.output().indexOf("m: 3");
        int idxZ = result.output().indexOf("z: 1");

        assertTrue(idxA < idxM);
        assertTrue(idxM < idxZ);
    }

    @Test
    void testKeyOrderRetainJsonToYaml() {
        String json = "{\"z\":1,\"a\":2,\"m\":3}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        ConvertResult result = service.convertJsonToYaml(request);

        int idxZ = result.output().indexOf("z: 1");
        int idxA = result.output().indexOf("a: 2");
        int idxM = result.output().indexOf("m: 3");

        assertTrue(idxZ < idxA);
        assertTrue(idxA < idxM);
    }

    @Test
    void testNullAndBooleanValuesJsonToYaml() {
        String json = "{\"active\":true,\"inactive\":false,\"empty\":null}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        ConvertResult result = service.convertJsonToYaml(request);

        assertTrue(result.output().contains("active: true"));
        assertTrue(result.output().contains("inactive: false"));
        assertTrue(result.output().contains("empty: null"));
    }

    @Test
    void testNullAndBooleanValuesYamlToJson() {
        String yaml = """
                active: true
                inactive: false
                empty: null
                missing: ~
                """;
        YamlToJsonRequest request = new YamlToJsonRequest(
                yaml,
                IndentStyle.SPACE,
                2,
                KeyOrder.RETAIN,
                100
        );

        ConvertResult result = service.convertYamlToJson(request);

        assertTrue(result.output().contains("\"active\": true"));
        assertTrue(result.output().contains("\"inactive\": false"));
    }

    @Test
    void testNumberPrecisionJsonToYaml() {
        String json = "{\"int\":42,\"float\":3.14159,\"neg\":-100,\"zero\":0}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        ConvertResult result = service.convertJsonToYaml(request);

        assertTrue(result.output().contains("int: 42"));
        assertTrue(result.output().contains("float: 3.14159"));
        assertTrue(result.output().contains("neg: -100"));
        assertTrue(result.output().contains("zero: 0"));
    }

    @Test
    void testStringWithSpecialCharsJsonToYaml() {
        String json = "{\"key with space\":\"value\",\"colon:key\":\"test\",\"newline\":\"hello\\nworld\"}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        ConvertResult result = service.convertJsonToYaml(request);

        assertNotNull(result);
        assertTrue(result.output().contains("value"));
        assertTrue(result.output().contains("test"));
    }

    @Test
    void testTabIndentJsonToYaml() {
        String json = "{\"name\":\"Alice\",\"age\":30}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.TAB,
                4,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        ConvertResult result = service.convertJsonToYaml(request);

        assertTrue(result.output().contains("name: Alice"));
        assertTrue(result.output().contains("age: 30"));
    }

    @Test
    void testEmptyObjectAndArrayJsonToYaml() {
        String json = "{\"emptyObj\":{},\"emptyArr\":[]}";
        JsonToYamlRequest request = new JsonToYamlRequest(
                json,
                IndentStyle.SPACE,
                2,
                QuoteStyle.AUTO,
                InlineStyle.EXPANDED,
                KeyOrder.RETAIN,
                100
        );

        ConvertResult result = service.convertJsonToYaml(request);

        assertTrue(result.output().contains("emptyObj: {}"));
        assertTrue(result.output().contains("emptyArr: []"));
    }

    @Test
    void testQuotedKeysInYamlToJson() {
        String yaml = """
                "key with space": value
                'single quoted key': test
                """;
        YamlToJsonRequest request = new YamlToJsonRequest(
                yaml,
                IndentStyle.SPACE,
                2,
                KeyOrder.RETAIN,
                100
        );

        ConvertResult result = service.convertYamlToJson(request);

        assertTrue(result.output().contains("key with space"));
        assertTrue(result.output().contains("single quoted key"));
    }
}
