package com.devtools.idstyle.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.idstyle.IdStyle;
import com.devtools.idstyle.IdStyleBatchRequest;
import com.devtools.idstyle.IdStyleBatchResult;
import com.devtools.idstyle.IdStyleConvertRequest;
import com.devtools.idstyle.IdStyleConvertResult;
import com.devtools.idstyle.IdStyleException;
import com.devtools.idstyle.IdStyleService;

class IdStyleContractTest {

    private IdStyleService service;

    @BeforeEach
    void setUp() {
        service = new IdStyleService();
    }

    @Test
    void testHttpContractSingleConvertSuccess() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "camelCaseExample",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertNotNull(result);
        assertEquals("camelCaseExample", result.sourceIdentifier());
        assertEquals(IdStyle.CAMEL_CASE, result.sourceStyle());
        assertEquals(IdStyle.SNAKE_CASE, result.targetStyle());
        assertEquals("camel_case_example", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testHttpContractSingleConvertErrorNull() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                null,
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testHttpContractSingleConvertErrorEmpty() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("EMPTY_INPUT", e.getErrorCode());
    }

    @Test
    void testHttpContractSingleConvertErrorInvalidChar() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "invalid.name",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("INVALID_CHARACTER", e.getErrorCode());
    }

    @Test
    void testHttpContractSingleConvertErrorTooLong() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 129; i++) {
            sb.append('a');
        }
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                sb.toString(),
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("INPUT_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testHttpContractBatchConvertSuccess() {
        IdStyleConvertRequest item1 = new IdStyleConvertRequest(
                "camelCaseExample",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertRequest item2 = new IdStyleConvertRequest(
                "snake_case_example",
                IdStyle.SNAKE_CASE,
                IdStyle.CAMEL_CASE
        );

        IdStyleBatchRequest request = new IdStyleBatchRequest(
                Arrays.asList(item1, item2),
                false
        );
        IdStyleBatchResult result = service.batchConvert(request);

        assertTrue(result.allSuccess());
        assertEquals(2, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals(2, result.items().size());

        for (IdStyleBatchResult.BatchResultItem item : result.items()) {
            assertTrue(item.success());
            assertNull(item.errorCode());
            assertNull(item.errorMessage());
            assertNotNull(item.result());
        }

        assertEquals("camel_case_example", result.items().get(0).result().result());
        assertEquals("snakeCaseExample", result.items().get(1).result().result());
    }

    @Test
    void testHttpContractBatchConvertPartialFailure() {
        IdStyleConvertRequest item1 = new IdStyleConvertRequest(
                "validName",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertRequest item2 = new IdStyleConvertRequest(
                "",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertRequest item3 = new IdStyleConvertRequest(
                "anotherValid",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );

        IdStyleBatchRequest request = new IdStyleBatchRequest(
                Arrays.asList(item1, item2, item3),
                false
        );
        IdStyleBatchResult result = service.batchConvert(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());

        assertTrue(result.items().get(0).success());
        assertNotNull(result.items().get(0).result());

        assertFalse(result.items().get(1).success());
        assertNotNull(result.items().get(1).errorCode());
        assertNotNull(result.items().get(1).errorMessage());
        assertNull(result.items().get(1).result());

        assertTrue(result.items().get(2).success());
        assertNotNull(result.items().get(2).result());
    }

    @Test
    void testContractLimits() {
        assertEquals(128, IdStyleService.getMaxSingleIdLength());
        assertEquals(100, IdStyleService.getMaxBatchSize());
        assertEquals(5000, IdStyleService.getMaxBatchTotalLength());
    }

    @Test
    void testContractIdStyleEnum() {
        assertEquals(5, IdStyle.values().length);
        assertNotNull(IdStyle.CAMEL_CASE);
        assertNotNull(IdStyle.SNAKE_CASE);
        assertNotNull(IdStyle.PASCAL_CASE);
        assertNotNull(IdStyle.KEBAB_CASE);
        assertNotNull(IdStyle.SCREAMING_SNAKE_CASE);
    }

    @Test
    void testCurlExampleValidationSingle() {
        String curlExampleId = "XMLParser";
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                curlExampleId,
                IdStyle.PASCAL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("xml_parser", result.result());
        assertEquals(2, result.tokenCount());
    }

    @Test
    void testCurlExampleValidationBatch() {
        IdStyleConvertRequest item1 = new IdStyleConvertRequest(
                "myExampleField",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertRequest item2 = new IdStyleConvertRequest(
                "another_test_value",
                IdStyle.SNAKE_CASE,
                IdStyle.PASCAL_CASE
        );

        IdStyleBatchRequest request = new IdStyleBatchRequest(
                Arrays.asList(item1, item2),
                false
        );
        IdStyleBatchResult result = service.batchConvert(request);

        assertTrue(result.allSuccess());
        assertEquals("my_example_field", result.items().get(0).result().result());
        assertEquals("AnotherTestValue", result.items().get(1).result().result());
    }

    @Test
    void testErrorResponseFieldsContract() {
        try {
            service.convert(new IdStyleConvertRequest("invalid.name", IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE));
            fail("Should have thrown exception");
        } catch (IdStyleException e) {
            assertNotNull(e.getErrorCode());
            assertNotNull(e.getMessage());
            assertEquals("INVALID_CHARACTER", e.getErrorCode());
            assertTrue(e.getMessage().length() > 0);
        }
    }

    @Test
    void testResponseFieldConsistency() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "testFieldName",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result = service.convert(request);

        assertEquals("testFieldName", result.sourceIdentifier());
        assertEquals(IdStyle.CAMEL_CASE, result.sourceStyle());
        assertEquals(IdStyle.SNAKE_CASE, result.targetStyle());
        assertEquals("test_field_name", result.result());
        assertEquals(3, result.tokenCount());
    }

    @Test
    void testContinuousAbbreviationContract() {
        IdStyleConvertRequest request1 = new IdStyleConvertRequest(
                "XMLParser",
                IdStyle.PASCAL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result1 = service.convert(request1);
        assertEquals("xml_parser", result1.result());

        IdStyleConvertRequest request2 = new IdStyleConvertRequest(
                "HTTPServiceV2",
                IdStyle.PASCAL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result2 = service.convert(request2);
        assertEquals("http_service_v2", result2.result());

        IdStyleConvertRequest request3 = new IdStyleConvertRequest(
                "getURL",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result3 = service.convert(request3);
        assertEquals("get_url", result3.result());
    }

    @Test
    void testUnderscorePreservationContract() {
        IdStyleConvertRequest request1 = new IdStyleConvertRequest(
                "__privateField",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleConvertResult result1 = service.convert(request1);
        assertEquals("__private_field", result1.result());

        IdStyleConvertRequest request2 = new IdStyleConvertRequest(
                "deprecated_",
                IdStyle.SNAKE_CASE,
                IdStyle.CAMEL_CASE
        );
        IdStyleConvertResult result2 = service.convert(request2);
        assertEquals("deprecated_", result2.result());
    }

    @Test
    void testDeterministicOutput() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "myExampleField",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );

        IdStyleConvertResult result1 = service.convert(request);
        IdStyleConvertResult result2 = service.convert(request);
        IdStyleConvertResult result3 = service.convert(request);

        assertEquals(result1.result(), result2.result());
        assertEquals(result2.result(), result3.result());
        assertEquals("my_example_field", result1.result());
    }

    @Test
    void testRoundTripDeterminism() {
        String original = "complexExampleFieldName";
        IdStyleConvertRequest toSnake = new IdStyleConvertRequest(
                original,
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        String snake = service.convert(toSnake).result();

        IdStyleConvertRequest toCamel = new IdStyleConvertRequest(
                snake,
                IdStyle.SNAKE_CASE,
                IdStyle.CAMEL_CASE
        );
        String camel = service.convert(toCamel).result();

        assertEquals(original, camel);
    }

    @Test
    void testAllStyleConversionsContract() {
        String source = "testExampleValue";

        IdStyleConvertRequest toSnake = new IdStyleConvertRequest(source, IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);
        assertEquals("test_example_value", service.convert(toSnake).result());

        IdStyleConvertRequest toPascal = new IdStyleConvertRequest(source, IdStyle.CAMEL_CASE, IdStyle.PASCAL_CASE);
        assertEquals("TestExampleValue", service.convert(toPascal).result());

        IdStyleConvertRequest toKebab = new IdStyleConvertRequest(source, IdStyle.CAMEL_CASE, IdStyle.KEBAB_CASE);
        assertEquals("test-example-value", service.convert(toKebab).result());

        IdStyleConvertRequest toScreaming = new IdStyleConvertRequest(source, IdStyle.CAMEL_CASE, IdStyle.SCREAMING_SNAKE_CASE);
        assertEquals("TEST_EXAMPLE_VALUE", service.convert(toScreaming).result());

        IdStyleConvertRequest toCamel = new IdStyleConvertRequest(source, IdStyle.CAMEL_CASE, IdStyle.CAMEL_CASE);
        assertEquals(source, service.convert(toCamel).result());
    }
}
