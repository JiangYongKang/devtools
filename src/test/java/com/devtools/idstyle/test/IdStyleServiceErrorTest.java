package com.devtools.idstyle.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.idstyle.IdStyle;
import com.devtools.idstyle.IdStyleBatchRequest;
import com.devtools.idstyle.IdStyleBatchResult;
import com.devtools.idstyle.IdStyleConvertRequest;
import com.devtools.idstyle.IdStyleException;
import com.devtools.idstyle.IdStyleService;

class IdStyleServiceErrorTest {

    private IdStyleService service;

    @BeforeEach
    void setUp() {
        service = new IdStyleService();
    }

    @Test
    void testNullRequest() {
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testNullIdentifier() {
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
    void testEmptyIdentifier() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("EMPTY_INPUT", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testNullSourceStyle() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "validName",
                null,
                IdStyle.SNAKE_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testNullTargetStyle() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "validName",
                IdStyle.CAMEL_CASE,
                null
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testInvalidCharacterSpace() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "invalid name",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("INVALID_CHARACTER", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testInvalidCharacterDot() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "invalid.name",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("INVALID_CHARACTER", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testInvalidCharacterAt() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "@invalid",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("INVALID_CHARACTER", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testTooLongIdentifier() {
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
        assertNotNull(e.getMessage());
    }

    @Test
    void testBoundaryLength128Characters() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 128; i++) {
            sb.append('a');
        }
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                sb.toString(),
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        assertDoesNotThrow(() -> service.convert(request));
    }

    @Test
    void testBatchNullRequest() {
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.batchConvert(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testBatchNullItems() {
        IdStyleBatchRequest request = new IdStyleBatchRequest(null, false);
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.batchConvert(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testBatchTooLarge() {
        IdStyleConvertRequest[] items = new IdStyleConvertRequest[101];
        for (int i = 0; i < 101; i++) {
            items[i] = new IdStyleConvertRequest("a" + i, IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);
        }
        IdStyleBatchRequest request = new IdStyleBatchRequest(Arrays.asList(items), false);
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.batchConvert(request));
        assertEquals("BATCH_TOO_LARGE", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testBatchBoundarySize100() {
        IdStyleConvertRequest[] items = new IdStyleConvertRequest[100];
        for (int i = 0; i < 100; i++) {
            items[i] = new IdStyleConvertRequest("a" + i, IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);
        }
        IdStyleBatchRequest request = new IdStyleBatchRequest(Arrays.asList(items), false);
        assertDoesNotThrow(() -> service.batchConvert(request));
    }

    @Test
    void testBatchTooLongTotal() {
        IdStyleConvertRequest[] items = new IdStyleConvertRequest[50];
        StringBuilder longId = new StringBuilder();
        for (int i = 0; i < 128; i++) {
            longId.append('a');
        }
        for (int i = 0; i < 50; i++) {
            items[i] = new IdStyleConvertRequest(longId.toString(), IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);
        }
        IdStyleBatchRequest request = new IdStyleBatchRequest(Arrays.asList(items), false);
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.batchConvert(request));
        assertEquals("BATCH_TOO_LONG", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testBatchPartialFailureNoFailFast() {
        IdStyleConvertRequest item1 = new IdStyleConvertRequest("validName", IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);
        IdStyleConvertRequest item2 = new IdStyleConvertRequest("", IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);
        IdStyleConvertRequest item3 = new IdStyleConvertRequest("anotherValid", IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);

        IdStyleBatchRequest request = new IdStyleBatchRequest(
                Arrays.asList(item1, item2, item3),
                false
        );

        IdStyleBatchResult result = service.batchConvert(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(3, result.items().size());

        assertTrue(result.items().get(0).success());
        assertEquals("valid_name", result.items().get(0).result().result());

        assertFalse(result.items().get(1).success());
        assertEquals("EMPTY_INPUT", result.items().get(1).errorCode());
        assertNotNull(result.items().get(1).errorMessage());
        assertNull(result.items().get(1).result());

        assertTrue(result.items().get(2).success());
        assertEquals("another_valid", result.items().get(2).result().result());
    }

    @Test
    void testBatchPartialFailureFailFast() {
        IdStyleConvertRequest item1 = new IdStyleConvertRequest("validName", IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);
        IdStyleConvertRequest item2 = new IdStyleConvertRequest("", IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);
        IdStyleConvertRequest item3 = new IdStyleConvertRequest("anotherValid", IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);

        IdStyleBatchRequest request = new IdStyleBatchRequest(
                Arrays.asList(item1, item2, item3),
                true
        );

        IdStyleBatchResult result = service.batchConvert(request);

        assertFalse(result.allSuccess());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(2, result.items().size());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
    }

    @Test
    void testBatchAllSuccess() {
        IdStyleConvertRequest item1 = new IdStyleConvertRequest("camelCase", IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);
        IdStyleConvertRequest item2 = new IdStyleConvertRequest("snake_case", IdStyle.SNAKE_CASE, IdStyle.CAMEL_CASE);

        IdStyleBatchRequest request = new IdStyleBatchRequest(
                Arrays.asList(item1, item2),
                false
        );

        IdStyleBatchResult result = service.batchConvert(request);

        assertTrue(result.allSuccess());
        assertEquals(2, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(0, result.failureCount());

        assertEquals("camel_case", result.items().get(0).result().result());
        assertEquals("snakeCase", result.items().get(1).result().result());
    }

    @Test
    void testBatchOrderPreservation() {
        IdStyleConvertRequest item1 = new IdStyleConvertRequest("firstItem", IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE);
        IdStyleConvertRequest item2 = new IdStyleConvertRequest("second_item", IdStyle.SNAKE_CASE, IdStyle.CAMEL_CASE);
        IdStyleConvertRequest item3 = new IdStyleConvertRequest("ThirdItem", IdStyle.PASCAL_CASE, IdStyle.KEBAB_CASE);

        IdStyleBatchRequest request = new IdStyleBatchRequest(
                Arrays.asList(item1, item2, item3),
                false
        );

        IdStyleBatchResult result = service.batchConvert(request);

        assertEquals(3, result.items().size());
        assertEquals(0, result.items().get(0).index());
        assertEquals(1, result.items().get(1).index());
        assertEquals(2, result.items().get(2).index());

        assertEquals("first_item", result.items().get(0).result().result());
        assertEquals("secondItem", result.items().get(1).result().result());
        assertEquals("third-item", result.items().get(2).result().result());
    }

    @Test
    void testErrorResponseFieldsContract() {
        try {
            service.convert(new IdStyleConvertRequest("", IdStyle.CAMEL_CASE, IdStyle.SNAKE_CASE));
            fail("Should have thrown exception");
        } catch (IdStyleException e) {
            assertNotNull(e.getErrorCode());
            assertNotNull(e.getMessage());
            assertEquals("EMPTY_INPUT", e.getErrorCode());
            assertTrue(e.getMessage().length() > 0);
        }
    }

    @Test
    void testUnderscoreOnlyIdentifier() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "___",
                IdStyle.SNAKE_CASE,
                IdStyle.CAMEL_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("EMPTY_INPUT", e.getErrorCode());
        assertNotNull(e.getMessage());
    }

    @Test
    void testInvalidCharacterSlash() {
        IdStyleConvertRequest request = new IdStyleConvertRequest(
                "invalid/name",
                IdStyle.CAMEL_CASE,
                IdStyle.SNAKE_CASE
        );
        IdStyleException e = assertThrows(IdStyleException.class, () -> service.convert(request));
        assertEquals("INVALID_CHARACTER", e.getErrorCode());
        assertNotNull(e.getMessage());
    }
}
