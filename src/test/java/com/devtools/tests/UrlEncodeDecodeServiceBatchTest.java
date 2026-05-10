package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.service.timestamp.BatchResult;
import com.devtools.service.url.BatchUrlEncodeDecodeRequest;
import com.devtools.service.url.UrlEncodeDecodeRequest;
import com.devtools.service.url.UrlEncodeDecodeResult;
import com.devtools.service.url.UrlEncodeDecodeService;
import com.devtools.service.url.UrlEncodeStyle;

class UrlEncodeDecodeServiceBatchTest {

    private UrlEncodeDecodeService service;

    @BeforeEach
    void setUp() {
        service = new UrlEncodeDecodeService();
    }

    @Test
    void testBatchAllSuccessEncode() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("hello", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("hello world", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("你好", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                true
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertTrue(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals("hello", result.items().get(0).result().result());
        assertEquals("hello%20world", result.items().get(1).result().result());
        assertEquals("%E4%BD%A0%E5%A5%BD", result.items().get(2).result().result());
    }

    @Test
    void testBatchAllSuccessDecode() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("hello", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("hello%20world", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("%E4%BD%A0%E5%A5%BD", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                true
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertTrue(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals("hello", result.items().get(0).result().result());
        assertEquals("hello world", result.items().get(1).result().result());
        assertEquals("你好", result.items().get(2).result().result());
    }

    @Test
    void testBatchMixedEncodeAndDecode() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("hello world", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("hello%20world", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                true
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertTrue(result.success());
        assertEquals(2, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals("hello%20world", result.items().get(0).result().result());
        assertEquals("ENCODE", result.items().get(0).result().action());
        assertEquals("hello world", result.items().get(1).result().result());
        assertEquals("DECODE", result.items().get(1).result().action());
    }

    @Test
    void testBatchPartialFailureNoFailFast() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("test1", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("test%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("test3", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                false
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals("INVALID_PERCENT_SEQUENCE", result.items().get(1).errorCode());
        assertTrue(result.items().get(2).success());
    }

    @Test
    void testBatchPartialFailureFailFast() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("test1", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("test%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("test3", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                true
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(2, result.items().size());
        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
    }

    @Test
    void testBatchOrderPreserved() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("first", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("second", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("third", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                true
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertEquals(0, result.items().get(0).index());
        assertEquals(1, result.items().get(1).index());
        assertEquals(2, result.items().get(2).index());
        assertEquals("first", result.items().get(0).result().result());
        assertEquals("second", result.items().get(1).result().result());
        assertEquals("third", result.items().get(2).result().result());
    }

    @Test
    void testBatchEmptyList() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(),
                true
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertTrue(result.success());
        assertEquals(0, result.totalCount());
        assertEquals(0, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals(0, result.items().size());
    }

    @Test
    void testBatchSingleItem() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("hello world", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                true
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertTrue(result.success());
        assertEquals(1, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(0, result.failureCount());
        assertEquals("hello%20world", result.items().get(0).result().result());
    }

    @Test
    void testBatchDifferentStyles() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("hello world", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("hello world", "ENCODE", "UTF-8", UrlEncodeStyle.FORM)
                ),
                true
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertTrue(result.success());
        assertEquals("hello%20world", result.items().get(0).result().result());
        assertEquals(UrlEncodeStyle.URI_COMPONENT, result.items().get(0).result().style());
        assertEquals("hello+world", result.items().get(1).result().result());
        assertEquals(UrlEncodeStyle.FORM, result.items().get(1).result().style());
    }

    @Test
    void testBatchAllFailureNoFailFast() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("test1%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("test2%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("test3%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                false
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(0, result.successCount());
        assertEquals(3, result.failureCount());
        assertEquals(3, result.items().size());
    }

    @Test
    void testBatchAllFailureFailFast() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("test1%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("test2%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("test3%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                true
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(0, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(1, result.items().size());
    }

    @Test
    void testBatchIndexCorrectInPartialFailure() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("ok1", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("fail%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("ok2", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("fail2%", "DECODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("ok3", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                false
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertEquals(0, result.items().get(0).index());
        assertEquals(1, result.items().get(1).index());
        assertEquals(2, result.items().get(2).index());
        assertEquals(3, result.items().get(3).index());
        assertEquals(4, result.items().get(4).index());
        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertTrue(result.items().get(2).success());
        assertFalse(result.items().get(3).success());
        assertTrue(result.items().get(4).success());
    }

    @Test
    void testBatchRoundTripMultipleItems() {
        String original1 = "hello world";
        String original2 = "你好世界";
        String original3 = "a=b&c=d";

        BatchUrlEncodeDecodeRequest encodeRequest = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest(original1, "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest(original2, "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest(original3, "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                true
        );

        BatchResult<UrlEncodeDecodeResult> encodeResult = service.batchProcess(encodeRequest);
        assertTrue(encodeResult.success());

        List<UrlEncodeDecodeRequest> decodeRequests = encodeResult.items().stream()
                .map(item -> new UrlEncodeDecodeRequest(
                        item.result().result(),
                        "DECODE",
                        "UTF-8",
                        UrlEncodeStyle.URI_COMPONENT
                ))
                .toList();

        BatchUrlEncodeDecodeRequest decodeRequest = new BatchUrlEncodeDecodeRequest(
                decodeRequests,
                true
        );

        BatchResult<UrlEncodeDecodeResult> decodeResult = service.batchProcess(decodeRequest);

        assertTrue(decodeResult.success());
        assertEquals(original1, decodeResult.items().get(0).result().result());
        assertEquals(original2, decodeResult.items().get(1).result().result());
        assertEquals(original3, decodeResult.items().get(2).result().result());
    }

    @Test
    void testBatchNullTextAtEndNoFailFast() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("test1", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("test2", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest(null, "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT)
                ),
                false
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(3, result.items().size());
    }

    @Test
    void testBatchDifferentCharsets() {
        BatchUrlEncodeDecodeRequest request = new BatchUrlEncodeDecodeRequest(
                List.of(
                        new UrlEncodeDecodeRequest("A", "ENCODE", "UTF-8", UrlEncodeStyle.URI_COMPONENT),
                        new UrlEncodeDecodeRequest("B", "ENCODE", "ISO-8859-1", UrlEncodeStyle.URI_COMPONENT)
                ),
                true
        );

        BatchResult<UrlEncodeDecodeResult> result = service.batchProcess(request);

        assertTrue(result.success());
        assertEquals("UTF-8", result.items().get(0).result().charset());
        assertEquals("ISO-8859-1", result.items().get(1).result().charset());
    }
}
