package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.service.url.UrlEncodeDecodeException;
import com.devtools.service.url.UrlEncodeDecodeRequest;
import com.devtools.service.url.UrlEncodeDecodeService;
import com.devtools.service.url.UrlEncodeStyle;

class UrlEncodeDecodeServiceErrorTest {

    private UrlEncodeDecodeService service;

    @BeforeEach
    void setUp() {
        service = new UrlEncodeDecodeService();
    }

    @Test
    void testNullRequestThrowsException() {
        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.encode(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("request"));
    }

    @Test
    void testNullTextThrowsException() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                null,
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.encode(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("text"));
    }

    @Test
    void testInvalidCharsetThrowsException() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test",
                "ENCODE",
                "INVALID-CHARSET-12345",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.encode(request)
        );

        assertEquals("INVALID_CHARSET", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("INVALID-CHARSET-12345"));
    }

    @Test
    void testInvalidActionThrowsException() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test",
                "INVALID_ACTION",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.process(request)
        );

        assertEquals("INVALID_ACTION", exception.getErrorCode());
        assertTrue(exception.getMessage().contains("INVALID_ACTION"));
    }

    @Test
    void testIncompletePercentSequenceThrowsException() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test%",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PERCENT_SEQUENCE", exception.getErrorCode());
    }

    @Test
    void testIncompletePercentSequenceAtEnd() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test%2",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PERCENT_SEQUENCE", exception.getErrorCode());
    }

    @Test
    void testInvalidHexCharacterThrowsException() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test%G0",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PERCENT_SEQUENCE", exception.getErrorCode());
    }

    @Test
    void testInvalidHexCharacterSecondPosition() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test%0Z",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PERCENT_SEQUENCE", exception.getErrorCode());
    }

    @Test
    void testProcessRequiresAction() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test",
                null,
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.process(request)
        );

        assertEquals("INVALID_ACTION", exception.getErrorCode());
    }

    @Test
    void testProcessWithBlankAction() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test",
                "   ",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.process(request)
        );

        assertEquals("INVALID_ACTION", exception.getErrorCode());
    }

    @Test
    void testMismatchedActionForEncodeEndpoint() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.encode(request)
        );

        assertEquals("INVALID_ACTION", exception.getErrorCode());
    }

    @Test
    void testMismatchedActionForDecodeEndpoint() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_ACTION", exception.getErrorCode());
    }

    @Test
    void testBatchProcessWithNullRequest() {
        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.batchProcess(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testBatchProcessWithNullItems() {
        com.devtools.service.url.BatchUrlEncodeDecodeRequest request =
                new com.devtools.service.url.BatchUrlEncodeDecodeRequest(null, false);

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.batchProcess(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullTextInBatchNoFailFast() {
        com.devtools.service.url.BatchUrlEncodeDecodeRequest request =
                new com.devtools.service.url.BatchUrlEncodeDecodeRequest(
                        java.util.List.of(
                                new UrlEncodeDecodeRequest("test", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                                new UrlEncodeDecodeRequest(null, "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                                new UrlEncodeDecodeRequest("test2", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                        ),
                        false
                );

        com.devtools.service.timestamp.BatchResult<com.devtools.service.url.UrlEncodeDecodeResult> result =
                service.batchProcess(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals("NULL_INPUT", result.items().get(1).errorCode());
        assertTrue(result.items().get(2).success());
    }

    @Test
    void testInvalidCharsetInBatchNoFailFast() {
        com.devtools.service.url.BatchUrlEncodeDecodeRequest request =
                new com.devtools.service.url.BatchUrlEncodeDecodeRequest(
                        java.util.List.of(
                                new UrlEncodeDecodeRequest("test1", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                                new UrlEncodeDecodeRequest("test2", "ENCODE", "INVALID", UrlEncodeStyle.URI_COMPONENT),
                                new UrlEncodeDecodeRequest("test3", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                        ),
                        false
                );

        com.devtools.service.timestamp.BatchResult<com.devtools.service.url.UrlEncodeDecodeResult> result =
                service.batchProcess(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals("INVALID_CHARSET", result.items().get(1).errorCode());
    }

    @Test
    void testInvalidPercentSequenceInBatchNoFailFast() {
        com.devtools.service.url.BatchUrlEncodeDecodeRequest request =
                new com.devtools.service.url.BatchUrlEncodeDecodeRequest(
                        java.util.List.of(
                                new UrlEncodeDecodeRequest("hello%20world", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                                new UrlEncodeDecodeRequest("test%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                                new UrlEncodeDecodeRequest("%E4%BD%A0", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                        ),
                        false
                );

        com.devtools.service.timestamp.BatchResult<com.devtools.service.url.UrlEncodeDecodeResult> result =
                service.batchProcess(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals("INVALID_PERCENT_SEQUENCE", result.items().get(1).errorCode());
    }

    @Test
    void testInvalidActionInBatchNoFailFast() {
        com.devtools.service.url.BatchUrlEncodeDecodeRequest request =
                new com.devtools.service.url.BatchUrlEncodeDecodeRequest(
                        java.util.List.of(
                                new UrlEncodeDecodeRequest("test1", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                                new UrlEncodeDecodeRequest("test2", "INVALID", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                                new UrlEncodeDecodeRequest("test3", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                        ),
                        false
                );

        com.devtools.service.timestamp.BatchResult<com.devtools.service.url.UrlEncodeDecodeResult> result =
                service.batchProcess(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals("INVALID_ACTION", result.items().get(1).errorCode());
    }

    @Test
    void testBlankCharsetDefaultsToUtf8() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "test",
                "ENCODE",
                "   ",
                UrlEncodeStyle.URI_COMPONENT
        );

        com.devtools.service.url.UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("UTF-8", result.charset());
    }

    @Test
    void testNullActionInBatchNoFailFast() {
        com.devtools.service.url.BatchUrlEncodeDecodeRequest request =
                new com.devtools.service.url.BatchUrlEncodeDecodeRequest(
                        java.util.List.of(
                                new UrlEncodeDecodeRequest("test1", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                                new UrlEncodeDecodeRequest("test2", null, "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                                new UrlEncodeDecodeRequest("test3", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                        ),
                        false
                );

        com.devtools.service.timestamp.BatchResult<com.devtools.service.url.UrlEncodeDecodeResult> result =
                service.batchProcess(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals("INVALID_ACTION", result.items().get(1).errorCode());
    }

    @Test
    void testErrorMessagesAreTruncated() {
        StringBuilder longString = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            longString.append("a");
        }
        longString.append("%");

        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                longString.toString(),
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeException exception = assertThrows(
                UrlEncodeDecodeException.class,
                () -> service.decode(request)
        );

        assertTrue(exception.getMessage().length() < 300);
    }
}
