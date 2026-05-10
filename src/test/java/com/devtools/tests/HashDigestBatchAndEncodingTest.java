package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.digest.BatchHashDigestRequest;
import com.devtools.digest.HashAlgorithm;
import com.devtools.digest.HashDigestException;
import com.devtools.digest.HashDigestRequest;
import com.devtools.digest.HashDigestResult;
import com.devtools.digest.HashDigestService;
import com.devtools.digest.HashOutputFormat;
import com.devtools.service.timestamp.BatchResult;

class HashDigestBatchAndEncodingTest {

    private HashDigestService service;

    @BeforeEach
    void setUp() {
        service = new HashDigestService();
    }

    @Test
    void testBatchAllSuccess() {
        List<HashDigestRequest> items = List.of(
                HashDigestRequest.fromBytes("item1".getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_256),
                HashDigestRequest.fromBytes("item2".getBytes(StandardCharsets.UTF_8), HashAlgorithm.MD5),
                HashDigestRequest.fromBytes("item3".getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_1)
        );
        BatchHashDigestRequest batchRequest = new BatchHashDigestRequest(items, false);

        BatchResult<HashDigestResult> result = service.batchDigest(batchRequest);

        assertTrue(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(3, result.successCount());
        assertEquals(0, result.failureCount());

        for (int i = 0; i < 3; i++) {
            BatchResult.BatchResultItem<HashDigestResult> item = result.items().get(i);
            assertEquals(i, item.index());
            assertTrue(item.success());
            assertNotNull(item.result());
            assertNull(item.errorCode());
            assertNull(item.errorMessage());
        }
    }

    @Test
    void testBatchPartialFailureFailFast() {
        List<HashDigestRequest> items = List.of(
                HashDigestRequest.fromBytes("item1".getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_256),
                new HashDigestRequest(null, null, null, null, null, "invalid-item"),
                HashDigestRequest.fromBytes("item3".getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_1)
        );
        BatchHashDigestRequest batchRequest = new BatchHashDigestRequest(items, true);

        BatchResult<HashDigestResult> result = service.batchDigest(batchRequest);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(1, result.successCount());
        assertEquals(1, result.failureCount());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertEquals("INVALID_REQUEST", result.items().get(1).errorCode());
        assertEquals(2, result.items().size());
    }

    @Test
    void testBatchPartialFailureContinue() {
        List<HashDigestRequest> items = List.of(
                HashDigestRequest.fromBytes("item1".getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_256),
                new HashDigestRequest(null, null, null, null, null, "invalid-item"),
                HashDigestRequest.fromBytes("item3".getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_1)
        );
        BatchHashDigestRequest batchRequest = new BatchHashDigestRequest(items, false);

        BatchResult<HashDigestResult> result = service.batchDigest(batchRequest);

        assertFalse(result.success());
        assertEquals(3, result.totalCount());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
        assertEquals(3, result.items().size());

        assertTrue(result.items().get(0).success());
        assertFalse(result.items().get(1).success());
        assertTrue(result.items().get(2).success());
    }

    @Test
    void testBatchOrderPreserved() {
        String text1 = "first";
        String text2 = "second";
        String text3 = "third";

        List<HashDigestRequest> items = List.of(
                HashDigestRequest.fromText(text1, HashAlgorithm.SHA_256),
                HashDigestRequest.fromText(text2, HashAlgorithm.SHA_256),
                HashDigestRequest.fromText(text3, HashAlgorithm.SHA_256)
        );
        BatchHashDigestRequest batchRequest = new BatchHashDigestRequest(items, false);

        BatchResult<HashDigestResult> result = service.batchDigest(batchRequest);

        assertEquals(3, result.items().size());

        String expected1 = service.digestTextToHexLowercase(text1, HashAlgorithm.SHA_256);
        String expected2 = service.digestTextToHexLowercase(text2, HashAlgorithm.SHA_256);
        String expected3 = service.digestTextToHexLowercase(text3, HashAlgorithm.SHA_256);

        assertEquals(expected1, result.items().get(0).result().hash());
        assertEquals(expected2, result.items().get(1).result().hash());
        assertEquals(expected3, result.items().get(2).result().hash());
    }

    @Test
    void testBatchBusinessKeys() {
        List<HashDigestRequest> items = List.of(
                new HashDigestRequest("data1".getBytes(StandardCharsets.UTF_8), null, null, HashAlgorithm.SHA_256, null, "key-a"),
                new HashDigestRequest("data2".getBytes(StandardCharsets.UTF_8), null, null, HashAlgorithm.SHA_256, null, "key-b"),
                new HashDigestRequest("data3".getBytes(StandardCharsets.UTF_8), null, null, HashAlgorithm.SHA_256, null, "key-c")
        );
        BatchHashDigestRequest batchRequest = new BatchHashDigestRequest(items, false);

        BatchResult<HashDigestResult> result = service.batchDigest(batchRequest);

        assertEquals("key-a", result.items().get(0).result().businessKey());
        assertEquals("key-b", result.items().get(1).result().businessKey());
        assertEquals("key-c", result.items().get(2).result().businessKey());
    }

    @Test
    void testBatchDefaultFailFastIsFalse() {
        List<HashDigestRequest> items = List.of(
                HashDigestRequest.fromText("ok", HashAlgorithm.SHA_256),
                new HashDigestRequest(null, null, null, null, null, null),
                HashDigestRequest.fromText("ok2", HashAlgorithm.SHA_256)
        );
        BatchHashDigestRequest batchRequest = new BatchHashDigestRequest(items);

        BatchResult<HashDigestResult> result = service.batchDigest(batchRequest);

        assertEquals(3, result.items().size());
        assertEquals(2, result.successCount());
        assertEquals(1, result.failureCount());
    }

    @Test
    void testBatchNullRequestThrows() {
        HashDigestException e = assertThrows(HashDigestException.class, () -> {
            service.batchDigest(null);
        });
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBatchNullItemsThrows() {
        BatchHashDigestRequest request = new BatchHashDigestRequest(null, false);
        HashDigestException e = assertThrows(HashDigestException.class, () -> {
            service.batchDigest(request);
        });
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBatchEmptyList() {
        BatchHashDigestRequest request = new BatchHashDigestRequest(List.of(), false);
        BatchResult<HashDigestResult> result = service.batchDigest(request);

        assertTrue(result.success());
        assertEquals(0, result.totalCount());
        assertEquals(0, result.successCount());
        assertEquals(0, result.failureCount());
        assertTrue(result.items().isEmpty());
    }

    @Test
    void testTextDefaultCharsetIsUtf8() {
        String text = "中文测试";
        String utf8Hash = service.digestTextToHexLowercase(text, HashAlgorithm.SHA_256);
        String explicitUtf8 = service.digestTextToHexLowercase(text, "UTF-8", HashAlgorithm.SHA_256);
        assertEquals(utf8Hash, explicitUtf8);
    }

    @Test
    void testDifferentCharsetsProduceDifferentHashes() {
        String text = "你好";
        String utf8Hash = service.digestTextToHexLowercase(text, "UTF-8", HashAlgorithm.SHA_256);
        String gbkHash = service.digestTextToHexLowercase(text, "GBK", HashAlgorithm.SHA_256);

        assertFalse(utf8Hash.equals(gbkHash));
    }

    @Test
    void testTextPathEqualsBytePath() {
        String text = "test content 123";
        Charset charset = StandardCharsets.UTF_8;
        byte[] bytes = text.getBytes(charset);

        String textHash = service.digestTextToHexLowercase(text, "UTF-8", HashAlgorithm.SHA_256);
        String byteHash = service.digestToHexLowercase(bytes, HashAlgorithm.SHA_256);

        assertEquals(byteHash, textHash);
    }

    @Test
    void testTextPathEqualsBytePathGbk() {
        String text = "中文内容";
        java.nio.charset.Charset gbk = java.nio.charset.Charset.forName("GBK");
        byte[] bytes = text.getBytes(gbk);

        String textHash = service.digestTextToHexLowercase(text, "GBK", HashAlgorithm.SHA_256);
        String byteHash = service.digestToHexLowercase(bytes, HashAlgorithm.SHA_256);

        assertEquals(byteHash, textHash);
    }

    @Test
    void testInvalidCharsetThrows() {
        HashDigestException e = assertThrows(HashDigestException.class, () -> {
            service.digestTextToHexLowercase("test", "INVALID-CHARSET-XYZ", HashAlgorithm.SHA_256);
        });
        assertEquals("INVALID_CHARSET", e.getErrorCode());
    }

    @Test
    void testNullTextThrows() {
        HashDigestException e = assertThrows(HashDigestException.class, () -> {
            service.digestTextToHexLowercase(null, HashAlgorithm.SHA_256);
        });
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testTextToBytes() {
        String text = "test";
        byte[] textBytes = service.digestTextToBytes(text, HashAlgorithm.SHA_256);
        byte[] directBytes = service.digestToBytes(text.getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_256);
        assertArrayEquals(directBytes, textBytes);
    }

    @Test
    void testTextToBytesWithCharset() {
        String text = "test";
        byte[] textBytes = service.digestTextToBytes(text, "UTF-8", HashAlgorithm.SHA_256);
        byte[] directBytes = service.digestToBytes(text.getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_256);
        assertArrayEquals(directBytes, textBytes);
    }

    @Test
    void testTextToBase64() {
        String text = "base64 test";
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        String textBase64 = service.digestTextToBase64(text, HashAlgorithm.SHA_256);
        String byteBase64 = service.digestToBase64(bytes, HashAlgorithm.SHA_256);
        assertEquals(byteBase64, textBase64);
    }

    @Test
    void testTextToHexUppercase() {
        String text = "uppercase test";
        String lower = service.digestTextToHexLowercase(text, HashAlgorithm.SHA_256);
        String upper = service.digestTextToHexUppercase(text, HashAlgorithm.SHA_256);
        assertEquals(lower.toUpperCase(), upper);
    }

    @Test
    void testFromTextWithCharsetObject() {
        String text = "test";
        HashDigestRequest request = HashDigestRequest.fromText(text, StandardCharsets.UTF_8, HashAlgorithm.SHA_256);
        assertEquals("UTF-8", request.charset());
        assertEquals(text, request.text());
        assertEquals(HashAlgorithm.SHA_256, request.algorithm());
    }

    @Test
    void testFromTextWithNullCharsetObject() {
        String text = "test";
        HashDigestRequest request = HashDigestRequest.fromText(text, (java.nio.charset.Charset) null, HashAlgorithm.SHA_256);
        assertEquals("UTF-8", request.charset());
    }

    @Test
    void testStreamFormats() {
        String text = "stream formats test";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        java.io.ByteArrayInputStream stream1 = new java.io.ByteArrayInputStream(data);
        java.io.ByteArrayInputStream stream2 = new java.io.ByteArrayInputStream(data);
        java.io.ByteArrayInputStream stream3 = new java.io.ByteArrayInputStream(data);

        String expectedLower = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        String expectedUpper = service.digestToHexUppercase(data, HashAlgorithm.SHA_256);
        String expectedBase64 = service.digestToBase64(data, HashAlgorithm.SHA_256);

        assertEquals(expectedLower, service.digestStreamToHexLowercase(stream1, HashAlgorithm.SHA_256));
        assertEquals(expectedUpper, service.digestStreamToHexUppercase(stream2, HashAlgorithm.SHA_256));
        assertEquals(expectedBase64, service.digestStreamToBase64(stream3, HashAlgorithm.SHA_256));
    }

    @Test
    void testStreamToBytes() {
        String text = "stream bytes test";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        java.io.ByteArrayInputStream stream = new java.io.ByteArrayInputStream(data);

        byte[] streamBytes = service.digestStreamToBytes(stream, HashAlgorithm.SHA_256);
        byte[] directBytes = service.digestToBytes(data, HashAlgorithm.SHA_256);

        assertArrayEquals(directBytes, streamBytes);
    }

    @Test
    void testRequestWithoutDataAndTextUsesEmpty() {
        HashDigestRequest request = new HashDigestRequest(null, null, null, HashAlgorithm.SHA_256, null, null);
        HashDigestResult result = service.digest(request);

        String expected = service.digestToHexLowercase(new byte[0], HashAlgorithm.SHA_256);
        assertEquals(expected, result.hash());
    }

    @Test
    void testRequestWithBothDataAndTextPrefersData() {
        byte[] data = "data content".getBytes(StandardCharsets.UTF_8);
        String text = "text content";
        HashDigestRequest request = new HashDigestRequest(data, text, null, HashAlgorithm.SHA_256, null, null);
        HashDigestResult result = service.digest(request);

        String expected = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        assertEquals(expected, result.hash());
    }

    @Test
    void testExceptionMessageContainsErrorCode() {
        HashDigestException e = new HashDigestException("TEST_CODE", "Test message");
        assertEquals("TEST_CODE", e.getErrorCode());
        assertEquals("Test message", e.getMessage());
    }

    @Test
    void testExceptionWithCause() {
        Exception cause = new Exception("Root cause");
        HashDigestException e = new HashDigestException("TEST_CODE", "Test message", cause);
        assertEquals("TEST_CODE", e.getErrorCode());
        assertEquals(cause, e.getCause());
    }

    @Test
    void testHashOutputFormatEnumValues() {
        assertNotNull(HashOutputFormat.valueOf("HEX_LOWERCASE"));
        assertNotNull(HashOutputFormat.valueOf("HEX_UPPERCASE"));
        assertNotNull(HashOutputFormat.valueOf("BASE64"));
    }

    @Test
    void testHashAlgorithmEnumValues() {
        assertEquals(6, HashAlgorithm.values().length);
        assertNotNull(HashAlgorithm.valueOf("MD5"));
        assertNotNull(HashAlgorithm.valueOf("SHA_1"));
        assertNotNull(HashAlgorithm.valueOf("SHA_224"));
        assertNotNull(HashAlgorithm.valueOf("SHA_256"));
        assertNotNull(HashAlgorithm.valueOf("SHA_384"));
        assertNotNull(HashAlgorithm.valueOf("SHA_512"));
    }
}
