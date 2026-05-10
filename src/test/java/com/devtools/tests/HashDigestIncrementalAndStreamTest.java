package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.digest.HashAlgorithm;
import com.devtools.digest.HashDigestBuilder;
import com.devtools.digest.HashDigestException;
import com.devtools.digest.HashDigestService;
import com.devtools.digest.HashOutputFormat;

class HashDigestIncrementalAndStreamTest {

    private HashDigestService service;

    @BeforeEach
    void setUp() {
        service = new HashDigestService();
    }

    @Test
    void testIncrementalVsOneShotMd5() {
        String fullText = "The quick brown fox jumps over the lazy dog";
        byte[] fullData = fullText.getBytes(StandardCharsets.UTF_8);

        String oneShot = service.digestToHexLowercase(fullData, HashAlgorithm.MD5);

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.MD5);
        builder.update("The quick brown fox ".getBytes(StandardCharsets.UTF_8));
        builder.update("jumps over ".getBytes(StandardCharsets.UTF_8));
        builder.update("the lazy dog".getBytes(StandardCharsets.UTF_8));
        String incremental = builder.completeToHexLowercase();

        assertEquals(oneShot, incremental);
    }

    @Test
    void testIncrementalVsOneShotSha1() {
        String fullText = "The quick brown fox jumps over the lazy dog";
        byte[] fullData = fullText.getBytes(StandardCharsets.UTF_8);

        String oneShot = service.digestToHexLowercase(fullData, HashAlgorithm.SHA_1);

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_1);
        builder.update("The quick brown fox ".getBytes(StandardCharsets.UTF_8));
        builder.update("jumps over ".getBytes(StandardCharsets.UTF_8));
        builder.update("the lazy dog".getBytes(StandardCharsets.UTF_8));
        String incremental = builder.completeToHexLowercase();

        assertEquals(oneShot, incremental);
    }

    @Test
    void testIncrementalVsOneShotSha256() {
        String fullText = "The quick brown fox jumps over the lazy dog";
        byte[] fullData = fullText.getBytes(StandardCharsets.UTF_8);

        String oneShot = service.digestToHexLowercase(fullData, HashAlgorithm.SHA_256);

        HashDigestBuilder builder = service.createBuilder(HashAlgorithm.SHA_256);
        builder.update("The quick brown fox ".getBytes(StandardCharsets.UTF_8));
        builder.update("jumps over ".getBytes(StandardCharsets.UTF_8));
        builder.update("the lazy dog".getBytes(StandardCharsets.UTF_8));
        String incremental = builder.completeToHexLowercase();

        assertEquals(oneShot, incremental);
    }

    @Test
    void testIncrementalVsOneShotSha512() {
        String fullText = "The quick brown fox jumps over the lazy dog";
        byte[] fullData = fullText.getBytes(StandardCharsets.UTF_8);

        String oneShot = service.digestToHexLowercase(fullData, HashAlgorithm.SHA_512);

        HashDigestBuilder builder = service.createBuilder(HashAlgorithm.SHA_512);
        builder.update("The quick brown fox ".getBytes(StandardCharsets.UTF_8));
        builder.update("jumps over ".getBytes(StandardCharsets.UTF_8));
        builder.update("the lazy dog".getBytes(StandardCharsets.UTF_8));
        String incremental = builder.completeToHexLowercase();

        assertEquals(oneShot, incremental);
    }

    @Test
    void testStreamVsOneShot() {
        String text = "Streaming data test content";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);

        String oneShot = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);

        InputStream stream = new ByteArrayInputStream(data);
        String streamResult = service.digestStreamToHexLowercase(stream, HashAlgorithm.SHA_256);

        assertEquals(oneShot, streamResult);
    }

    @Test
    void testBuilderStreamVsOneShot() {
        String text = "Builder stream test";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);

        String oneShot = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        InputStream stream = new ByteArrayInputStream(data);
        builder.updateFromStream(stream);
        String builderStreamResult = builder.completeToHexLowercase();

        assertEquals(oneShot, builderStreamResult);
    }

    @Test
    void testBuilderTextUpdate() {
        String text = "Hello World";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);

        String oneShot = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder.update(text);
        String textUpdateResult = builder.completeToHexLowercase();

        assertEquals(oneShot, textUpdateResult);
    }

    @Test
    void testBuilderTextUpdateWithCharset() {
        String text = "你好世界";

        String gbkOneShot = service.digestTextToHexLowercase(text, "GBK", HashAlgorithm.SHA_256);

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder.update(text, "GBK");
        String gbkBuilderResult = builder.completeToHexLowercase();

        assertEquals(gbkOneShot, gbkBuilderResult);
    }

    @Test
    void testBuilderGetAlgorithm() {
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        assertEquals(HashAlgorithm.SHA_256, builder.getAlgorithm());
    }

    @Test
    void testBuilderIsCompleted() {
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        assertFalse(builder.isCompleted());
        builder.update("test".getBytes(StandardCharsets.UTF_8));
        assertFalse(builder.isCompleted());
        builder.completeToHexLowercase();
        assertTrue(builder.isCompleted());
    }

    @Test
    void testBuilderCompleteThrowsAfterComplete() {
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder.update("test".getBytes(StandardCharsets.UTF_8));
        builder.completeToHexLowercase();

        HashDigestException e = assertThrows(HashDigestException.class, () -> {
            builder.update("more".getBytes(StandardCharsets.UTF_8));
        });
        assertEquals("BUILDER_ALREADY_COMPLETED", e.getErrorCode());
    }

    @Test
    void testBuilderReset() {
        String text1 = "First content";
        String text2 = "Second content";

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder.update(text1.getBytes(StandardCharsets.UTF_8));
        String firstResult = builder.completeToHexLowercase();

        builder.reset();
        assertFalse(builder.isCompleted());

        builder.update(text2.getBytes(StandardCharsets.UTF_8));
        String secondResult = builder.completeToHexLowercase();

        String expectedFirst = service.digestToHexLowercase(text1.getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_256);
        String expectedSecond = service.digestToHexLowercase(text2.getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_256);

        assertEquals(expectedFirst, firstResult);
        assertEquals(expectedSecond, secondResult);
    }

    @Test
    void testBuilderCompleteMultipleTimesReturnsSame() {
        String text = "test content";
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder.update(text.getBytes(StandardCharsets.UTF_8));

        String result1 = builder.completeToHexLowercase();
        String result2 = builder.completeToHexLowercase();
        String result3 = builder.completeToHexLowercase();

        assertEquals(result1, result2);
        assertEquals(result2, result3);
    }

    @Test
    void testBuilderCompleteToBytesClone() {
        String text = "test";
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder.update(text.getBytes(StandardCharsets.UTF_8));

        byte[] bytes1 = builder.completeToBytes();
        byte[] bytes2 = builder.completeToBytes();

        assertArrayEquals(bytes1, bytes2);
        assertFalse(bytes1 == bytes2);
    }

    @Test
    void testBuilderOutputFormats() {
        String text = "format test";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);

        String expectedHexLower = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        String expectedHexUpper = service.digestToHexUppercase(data, HashAlgorithm.SHA_256);
        String expectedBase64 = service.digestToBase64(data, HashAlgorithm.SHA_256);

        HashDigestBuilder builder1 = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder1.update(data);
        assertEquals(expectedHexLower, builder1.completeToHexLowercase());

        HashDigestBuilder builder2 = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder2.update(data);
        assertEquals(expectedHexUpper, builder2.completeToHexUppercase());

        HashDigestBuilder builder3 = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder3.update(data);
        assertEquals(expectedBase64, builder3.completeToBase64());
    }

    @Test
    void testBuilderCompleteWithFormatParameter() {
        String text = "format param test";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);

        String expectedLower = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        String expectedUpper = service.digestToHexUppercase(data, HashAlgorithm.SHA_256);
        String expectedBase64 = service.digestToBase64(data, HashAlgorithm.SHA_256);

        HashDigestBuilder builder1 = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder1.update(data);
        assertEquals(expectedLower, builder1.complete(HashOutputFormat.HEX_LOWERCASE));

        HashDigestBuilder builder2 = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder2.update(data);
        assertEquals(expectedUpper, builder2.complete(HashOutputFormat.HEX_UPPERCASE));

        HashDigestBuilder builder3 = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder3.update(data);
        assertEquals(expectedBase64, builder3.complete(HashOutputFormat.BASE64));
    }

    @Test
    void testBuilderNullFormatDefaultsToLowercase() {
        String text = "null format test";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);

        String expected = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder.update(data);
        assertEquals(expected, builder.complete(null));
    }

    @Test
    void testBuilderNullDataThrows() {
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        HashDigestException e = assertThrows(HashDigestException.class, () -> {
            builder.update((byte[]) null);
        });
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBuilderNullTextThrows() {
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        HashDigestException e = assertThrows(HashDigestException.class, () -> {
            builder.update((String) null);
        });
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBuilderNullStreamThrows() {
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        HashDigestException e = assertThrows(HashDigestException.class, () -> {
            builder.updateFromStream(null);
        });
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testBuilderInvalidCharsetThrows() {
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        HashDigestException e = assertThrows(HashDigestException.class, () -> {
            builder.update("test", "INVALID-CHARSET-NAME-12345");
        });
        assertEquals("INVALID_CHARSET", e.getErrorCode());
    }

    @Test
    void testBuilderManySmallUpdates() {
        String fullText = "abcdefghijklmnopqrstuvwxyz";
        byte[] fullData = fullText.getBytes(StandardCharsets.UTF_8);

        String expected = service.digestToHexLowercase(fullData, HashAlgorithm.SHA_256);

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        for (char c : fullText.toCharArray()) {
            builder.update(new byte[] { (byte) c });
        }
        String result = builder.completeToHexLowercase();

        assertEquals(expected, result);
    }

    @Test
    void testBuilderMixedUpdates() {
        String part1 = "Part1 ";
        String part2 = "Part2 ";
        byte[] part3 = "Part3".getBytes(StandardCharsets.UTF_8);
        String full = part1 + part2 + "Part3";

        String expected = service.digestToHexLowercase(full.getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_256);

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder.update(part1);
        builder.update(part2.getBytes(StandardCharsets.UTF_8));
        builder.update(part3);
        String result = builder.completeToHexLowercase();

        assertEquals(expected, result);
    }

    @Test
    void testBuilderUpdateWithOffset() {
        byte[] data = "XXHelloXX".getBytes(StandardCharsets.UTF_8);
        String expectedText = "Hello";
        String expected = service.digestToHexLowercase(expectedText.getBytes(StandardCharsets.UTF_8), HashAlgorithm.SHA_256);

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder.update(data, 2, 5);
        String result = builder.completeToHexLowercase();

        assertEquals(expected, result);
    }

    @Test
    void testEmptyBuilderEmptyData() {
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        String result = builder.completeToHexLowercase();
        String expected = service.digestToHexLowercase(new byte[0], HashAlgorithm.SHA_256);
        assertEquals(expected, result);
    }

    @Test
    void testServiceNullAlgorithmCreateBuilder() {
        HashDigestException e = assertThrows(HashDigestException.class, () -> {
            service.createBuilder(null);
        });
        assertEquals("INVALID_REQUEST", e.getErrorCode());
    }

    @Test
    void testFactoryCreateMethod() {
        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.MD5);
        assertEquals(HashAlgorithm.MD5, builder.getAlgorithm());
        assertFalse(builder.isCompleted());
    }

    @Test
    void testBase64Decodable() {
        String text = "test data";
        byte[] data = text.getBytes(StandardCharsets.UTF_8);

        HashDigestBuilder builder = HashDigestBuilder.create(HashAlgorithm.SHA_256);
        builder.update(data);
        String base64 = builder.completeToBase64();
        byte[] decoded = Base64.getDecoder().decode(base64);
        byte[] directBytes = service.digestToBytes(data, HashAlgorithm.SHA_256);

        assertArrayEquals(directBytes, decoded);
    }
}
