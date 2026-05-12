package com.devtools.idstyle.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.idstyle.IdStyle;
import com.devtools.idstyle.IdStyleConvertRequest;
import com.devtools.idstyle.IdStyleConvertResult;
import com.devtools.idstyle.IdStyleService;

class IdStyleServiceSuccessTest {

    private IdStyleService service;

    @BeforeEach
    void setUp() {
        service = new IdStyleService();
    }

    @Test
    void testCamelCaseToSnakeCase() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "camelCaseExample",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("camel_case_example", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testSnakeCaseToCamelCase() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "snake_case_example",
                IdStyle.SNAKE_CASE,
                IdStyle.CAMEL_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("snakeCaseExample", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testPascalCaseToCamelCase() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "PascalCaseExample",
                IdStyle.PASCAL_CASE,
                IdStyle.CAMEL_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("pascalCaseExample", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testCamelCaseToPascalCase() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "camelCaseExample",
                IdStyle.CAMEL_CASE,
                IdStyle.PASCAL_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("CamelCaseExample", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testSnakeCaseToKebabCase() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "snake_case_example",
                IdStyle.SNAKE_CASE,
                IdStyle.KEBAB_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("snake-case-example", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testToScreamingSnakeCase() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "camelCaseExample",
                IdStyle.CAMEL_CASE,
                IdStyle.SCREAMING_SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("CAMEL_CASE_EXAMPLE", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testContinuousAbbreviationXMLParser() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "XMLParser",
                IdStyle.PASCAL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("xml_parser", result.result());
        assertEquals(2, result.tokenCount());
    }

    @Test
    void testContinuousAbbreviationHTTPService() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "HTTPServiceV2",
                IdStyle.PASCAL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("http_service_v2", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testWithNumbers() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "http200Response",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("http_200_response", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testLeadingUnderscores() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "__privateField",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("__private_field", result.result());
        assertEquals(2, result.tokenCount());
    }

    @Test
    void testTrailingUnderscores() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "deprecated_",
                IdStyle.SNAKE_CASE,
                IdStyle.CAMEL_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("deprecated_", result.result());
        assertEquals(1, result.tokenCount());
    }

    @Test
    void testLeadingAndTrailingUnderscores() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "__internal__",
                IdStyle.SNAKE_CASE,
                IdStyle.CAMEL_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("__internal__", result.result());
        assertEquals(1, result.tokenCount());
    }

    @Test
    void testKebabCaseToCamelCase() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "kebab-case-example",
                IdStyle.KEBAB_CASE,
                IdStyle.CAMEL_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("kebabCaseExample", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testSingleToken() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "myfield",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("myfield", result.result());
        assertEquals(1, result.tokenCount());
    }

    @Test
    void testRoundTripCamelSnake() {
        String original = "myExampleFieldName";
        IdStyleConvertRequest toSnake = new IdStyleConvertRequest(
                original,
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult snakeResult = service.convert(toSnake);
        String snake = snakeResult.result();

        assertEquals("my_example_field_name", snake);

        IdStyleConvertRequest toCamel = new IdStyleConvertRequest(
                snake,
                IdStyle.SNAKE_CASE,
                IdStyle.CAMEL_CASE
        );
        IdStyleConvertResult camelResult = service.convert(toCamel);

        assertEquals(original, camelResult.result());
    }

    @Test
    void testRoundTripPascalSnake() {
        String original = "MyExampleFieldName";
        IdStyleConvertRequest toSnake = new IdStyleConvertRequest(
                original,
                IdStyle.PASCAL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult snakeResult = service.convert(toSnake);
        String snake = snakeResult.result();

        assertEquals("my_example_field_name", snake);

        IdStyleConvertRequest toPascal = new IdStyleConvertRequest(
                snake,
                IdStyle.SNAKE_CASE,
                IdStyle.PASCAL_CASE
        );
        IdStyleConvertResult pascalResult = service.convert(toPascal);

        assertEquals(original, pascalResult.result());
    }

    @Test
    void testSameStyleConversion() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "alreadyCamelCase",
                IdStyle.CAMEL_CASE,
                IdStyle.CAMEL_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("alreadyCamelCase", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testVersionInMiddle() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "api_v2_response",
                IdStyle.SNAKE_CASE,
                IdStyle.CAMEL_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("apiV2Response", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testUpperCaseSingleCharTokens() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "getAField",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("get_a_field", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testLimitsContract() {
        assertEquals(128, IdStyleService.getMaxSingleIdLength());
        assertEquals(100, IdStyleService.getMaxBatchSize());
        assertEquals(5000, IdStyleService.getMaxBatchTotalLength());
    }

    @Test
    void testIdStyleEnumValues() {
        assertEquals(5, IdStyle.values().length);
        assertNotNull(IdStyle.CAMEL_CASE);
        assertNotNull(IdStyle.SNAKE_CASE);
        assertNotNull(IdStyle.PASCAL_CASE);
        assertNotNull(IdStyle.KEBAB_CASE);
        assertNotNull(IdStyle.SCREAMING_SNAKE_CASE);
    }
}
