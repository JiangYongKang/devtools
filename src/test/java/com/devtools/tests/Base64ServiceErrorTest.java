package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.base64.Base64DecodeRequest;
import com.devtools.base64.Base64EncodeRequest;
import com.devtools.base64.Base64Exception;
import com.devtools.base64.Base64PaddingPolicy;
import com.devtools.base64.Base64Service;
import com.devtools.base64.Base64Variant;

class Base64ServiceErrorTest {

    private Base64Service service;

    @BeforeEach
    void setUp() {
        service = new Base64Service();
    }

    @Test
    void testNullEncodeRequest() {
        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.encode(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("request"));
    }

    @Test
    void testNullDecodeRequest() {
        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(null)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("request"));
    }

    @Test
    void testNullEncodeData() {
        Base64EncodeRequest request = new Base64EncodeRequest(
                null,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.encode(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("data"));
    }

    @Test
    void testNullDecodeText() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                null,
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("NULL_INPUT", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("text"));
    }

    @Test
    void testMalformedBase64WithInvalidCharacters() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8!V29ybGQ=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("MALFORMED_BASE64", exception.getErrorCode());
    }

    @Test
    void testRequiredPaddingMissing() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PADDING", exception.getErrorCode());
    }

    @Test
    void testForbiddenPaddingPresent() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.FORBIDDEN
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PADDING", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("forbidden"));
    }

    @Test
    void testIncorrectPaddingCount() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8===",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PADDING", exception.getErrorCode());
    }

    @Test
    void testInvalidLengthNotAligned() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PADDING", exception.getErrorCode());
        assertTrue(exception.getMessage().toLowerCase().contains("aligned"));
    }

    @Test
    void testUrlSafeVariantWithStandardChars() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8+",
                Base64Variant.URL_SAFE,
                Base64PaddingPolicy.OPTIONAL
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("MALFORMED_BASE64", exception.getErrorCode());
    }

    @Test
    void testStandardVariantWithUrlSafeChars() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8_",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.OPTIONAL
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("MALFORMED_BASE64", exception.getErrorCode());
    }

    @Test
    void testPaddingInMiddle() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGV=bG8=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("MALFORMED_BASE64", exception.getErrorCode());
    }

    @Test
    void testSingleCharacterInput() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "A",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PADDING", exception.getErrorCode());
    }

    @Test
    void testTwoCharactersInput() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "AA",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PADDING", exception.getErrorCode());
    }

    @Test
    void testThreeCharactersInput() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "AAA",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PADDING", exception.getErrorCode());
    }

    @Test
    void testErrorMessagesTruncated() {
        StringBuilder longString = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            longString.append("A");
        }
        longString.append("!");

        Base64DecodeRequest request = new Base64DecodeRequest(
                longString.toString(),
                Base64Variant.STANDARD,
                Base64PaddingPolicy.OPTIONAL
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertTrue(exception.getMessage().length() < 300);
        assertTrue(exception.getMessage().contains("truncated"));
    }

    @Test
    void testControlCharacterInput() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8\nV29ybGQ=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("MALFORMED_BASE64", exception.getErrorCode());
    }

    @Test
    void testSpaceCharacterInputStandard() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVs bG8=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("MALFORMED_BASE64", exception.getErrorCode());
    }

    @Test
    void testTabCharacterInputStandard() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVs\tbG8=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("MALFORMED_BASE64", exception.getErrorCode());
    }

    @Test
    void testMimeVariantAcceptsWhitespace() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVs bG8=\n",
                Base64Variant.MIME,
                Base64PaddingPolicy.REQUIRED
        );

        service.decode(request);
    }

    @Test
    void testInvalidBase64LastBlockBits() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "AAB=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.REQUIRED
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("MALFORMED_BASE64", exception.getErrorCode());
    }

    @Test
    void testForbiddenPaddingWithTwoPads() {
        Base64DecodeRequest request = new Base64DecodeRequest(
                "SGVsbG8=",
                Base64Variant.STANDARD,
                Base64PaddingPolicy.FORBIDDEN
        );

        Base64Exception exception = assertThrows(
                Base64Exception.class,
                () -> service.decode(request)
        );

        assertEquals("INVALID_PADDING", exception.getErrorCode());
    }
}
