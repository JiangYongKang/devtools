package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.base64.Base64DecodeRequest;
import com.devtools.base64.Base64EncodeRequest;
import com.devtools.base64.Base64PaddingPolicy;
import com.devtools.base64.Base64Result;
import com.devtools.base64.Base64Service;
import com.devtools.base64.Base64Variant;

class Base64ServiceSuccessTest {

    private Base64Service service;

    @BeforeEach
    void setUp() {
        service = new Base64Service();
    }

    @Test
    void testEncodeSimpleAscii() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.encode(request);

        assertEquals("SGVsbG8gV29ybGQ=", result.text());
        assertEquals("ENCODE", result.action());
        assertEquals(Base64Variant.STANDARD, result.variant());
        assertEquals(Base64PaddingPolicy.REQUIRED, result.paddingPolicy());
    }

    @Test
    void testDecodeSimpleAscii() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8gV29ybGQ=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.decode(request);

        assertArrayEquals("Hello World".getBytes(StandardCharsets.UTF_8), result.data());
    }

    @Test
    void testEncodeEmptyData() {
        byte[] data = new byte[0];
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.encode(request);

        assertEquals("", result.text());
    }

    @Test
    void testDecodeEmptyString() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.decode(request);

        assertArrayEquals(new byte[0], result.data());
    }

    @Test
    void testEncodeChineseCharacters() {
        byte[] data = "你好世界".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.encode(request);

        assertEquals("5L2g5aW95LiW55WM", result.text());
    }

    @Test
    void testDecodeChineseCharacters() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "5L2g5aW95LiW55WM",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.decode(request);

        assertArrayEquals("你好世界".getBytes(StandardCharsets.UTF_8), result.data());
    }

    @Test
    void testEncodeUrlSafeVariant() {
        byte[] data = "test/data+file".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.URL_SAFE,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.encode(request);

        assertNotNull(result.text());
    }

    @Test
    void testDecodeUrlSafeVariant() {
        byte[] original = "test/data+file".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest encodeRequest = new Base64EncodeRequest(
                original,
                Base64Variant.URL_SAFE,
                Base64PaddingPolicy.REQUIRED
        );
        Base64Result encodeResult = service.encode(encodeRequest);

        Base64DecodeRequest decodeRequest = new Base64DecodeRequest(
                encodeResult.text(),
                Base64Variant.URL_SAFE,
                Base64PaddingPolicy.REQUIRED
        );
        Base64Result decodeResult = service.decode(decodeRequest);

        assertArrayEquals(original, decodeResult.data());
    }

    @Test
    void testEncodeNoPadding() {
        byte[] data = "Hello".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.OPTIONAL
        );

        Base64Result result = service.encode(request);

        assertEquals("SGVsbG8", result.text());
    }

    @Test
    void testDecodeNoPaddingOptionalPolicy() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.OPTIONAL
        );

        Base64Result result = service.decode(request);

        assertArrayEquals("Hello".getBytes(StandardCharsets.UTF_8), result.data());
    }

    @Test
    void testEncodeForbiddenPadding() {
        byte[] data = "Hello".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.FORBIDDEN
        );

        Base64Result result = service.encode(request);

        assertEquals("SGVsbG8", result.text());
    }

    @Test
    void testDecodeForbiddenPadding() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.FORBIDDEN
        );

        Base64Result result = service.decode(request);

        assertArrayEquals("Hello".getBytes(StandardCharsets.UTF_8), result.data());
    }

    @Test
    void testEncodeMimeVariant() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.MIME,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.encode(request);

        assertNotNull(result.text());
    }

    @Test
    void testDecodeMimeVariantWithWhitespace() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVs\nbG8g\nV29ybGQ=",
                Base64Variant.MIME,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.decode(request);

        assertArrayEquals("Hello World".getBytes(StandardCharsets.UTF_8), result.data());
    }

    @Test
    void testDefaultVariant() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                null,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.encode(request);

        assertEquals(Base64Variant.STANDARD, result.variant());
        assertEquals("SGVsbG8gV29ybGQ=", result.text());
    }

    @Test
    void testDefaultPaddingPolicy() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.STANDARD,
                null
        );

        Base64Result result = service.encode(request);

        assertEquals(Base64PaddingPolicy.REQUIRED, result.paddingPolicy());
        assertEquals("SGVsbG8gV29ybGQ=", result.text());
    }

    @Test
    void testRoundTripStandardVariant() {
        byte[] original = "The quick brown fox jumps over the lazy dog".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest encodeRequest = new Base64EncodeRequest(
                original,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );
        Base64Result encodeResult = service.encode(encodeRequest);

        Base64DecodeRequest decodeRequest = new Base64DecodeRequest(
                encodeResult.text(),
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );
        Base64Result decodeResult = service.decode(decodeRequest);

        assertArrayEquals(original, decodeResult.data());
    }

    @Test
    void testRoundTripUrlSafeVariant() {
        byte[] original = "test/path+file?query=value".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest encodeRequest = new Base64EncodeRequest(
                original,
                Base64Variant.URL_SAFE,
                Base64PaddingPolicy.FORBIDDEN
        );
        Base64Result encodeResult = service.encode(encodeRequest);

        Base64DecodeRequest decodeRequest = new Base64DecodeRequest(
                encodeResult.text(),
                Base64Variant.URL_SAFE,
                Base64PaddingPolicy.FORBIDDEN
        );
        Base64Result decodeResult = service.decode(decodeRequest);

        assertArrayEquals(original, decodeResult.data());
    }

    @Test
    void testRoundTripMimeVariant() {
        byte[] original = "MIME encoded content for email attachments".getBytes(StandardCharsets.UTF_8);
        Base64EncodeRequest encodeRequest = new Base64EncodeRequest(
                original,
                Base64Variant.MIME,
                Base64PaddingPolicy.REQUIRED
        );
        Base64Result encodeResult = service.encode(encodeRequest);

        Base64DecodeRequest decodeRequest = new Base64DecodeRequest(
                encodeResult.text(),
                Base64Variant.MIME,
                Base64PaddingPolicy.REQUIRED
        );
        Base64Result decodeResult = service.decode(decodeRequest);

        assertArrayEquals(original, decodeResult.data());
    }

    @Test
    void testVariousDataLengths() {
        for (int len = 0; len < 10; len++) {
            byte[] data = new byte[len];
            for (int i = 0; i < len; i++) {
                data[i] = (byte) i;
            }

            Base64EncodeRequest encodeRequest = new Base64EncodeRequest(
                    data,
                    Base64Variant.STANDARD,
                    Base64PaddingPolicy.REQUIRED
            );
            Base64Result encodeResult = service.encode(encodeRequest);

            Base64DecodeRequest decodeRequest = new Base64DecodeRequest(
                    encodeResult.text(),
                    Base64Variant.STANDARD,
                    Base64PaddingPolicy.REQUIRED
            );
            Base64Result decodeResult = service.decode(decodeRequest);

            assertArrayEquals(data, decodeResult.data(), "Length: " + len);
        }
    }

    @Test
    void testBinaryDataWithAllByteValues() {
        byte[] data = new byte[256];
        for (int i = 0; i < 256; i++) {
            data[i] = (byte) i;
        }

        Base64EncodeRequest encodeRequest = new Base64EncodeRequest(
                data,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );
        Base64Result encodeResult = service.encode(encodeRequest);

        Base64DecodeRequest decodeRequest = new Base64DecodeRequest(
                encodeResult.text(),
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );
        Base64Result decodeResult = service.decode(decodeRequest);

        assertArrayEquals(data, decodeResult.data());
    }

    @Test
    void testPaddingRequiredPolicyWithPadding() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.decode(request);

        assertArrayEquals("Hello".getBytes(StandardCharsets.UTF_8), result.data());
    }

    @Test
    void testOptionalPolicyWithPadding() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.OPTIONAL
        );

        Base64Result result = service.decode(request);

        assertArrayEquals("Hello".getBytes(StandardCharsets.UTF_8), result.data());
    }

    @Test
    void testOptionalPolicyWithoutPadding() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.OPTIONAL
        );

        Base64Result result = service.decode(request);

        assertArrayEquals("Hello".getBytes(StandardCharsets.UTF_8), result.data());
    }

    @Test
    void testSingleByteEncoding() {
        byte[] data = new byte[]{0x00};
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.encode(request);

        assertEquals("AA==", result.text());
    }

    @Test
    void testTwoBytesEncoding() {
        byte[] data = new byte[]{0x00, 0x00};
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.encode(request);

        assertEquals("AAA=", result.text());
    }

    @Test
    void testThreeBytesEncoding() {
        byte[] data = new byte[]{0x00, 0x00, 0x00};
        Base64EncodeRequest request = new Base64EncodeRequest(
                data,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result result = service.encode(request);

        assertEquals("AAAA", result.text());
    }

    @Test
    void testUrlSafeSpecialCharacters() {
        byte[] data = new byte[]{(byte) 0xFB, (byte) 0xFF, (byte) 0xFE};
        Base64EncodeRequest encodeRequest = new Base64EncodeRequest(
                data,
                Base64Variant.URL_SAFE,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Result encodeResult = service.encode(encodeRequest);
        String encoded = encodeResult.text();

        Base64DecodeRequest decodeRequest = new Base64DecodeRequest(
                encoded,
                Base64Variant.URL_SAFE,
                Base64PaddingPolicy.REQUIRED
        );
        Base64Result decodeResult = service.decode(decodeRequest);

        assertArrayEquals(data, decodeResult.data());
    }
}
