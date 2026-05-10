package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.service.url.UrlEncodeDecodeRequest;
import com.devtools.service.url.UrlEncodeDecodeResult;
import com.devtools.service.url.UrlEncodeDecodeService;
import com.devtools.service.url.UrlEncodeStyle;

class UrlEncodeDecodeServiceSuccessTest {

    private UrlEncodeDecodeService service;

    @BeforeEach
    void setUp() {
        service = new UrlEncodeDecodeService();
    }

    @Test
    void testEncodeSimpleAscii() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "hello",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("hello", result.result());
        assertEquals("UTF-8", result.charset());
        assertEquals("ENCODE", result.action());
        assertEquals(UrlEncodeStyle.URI_COMPONENT, result.style());
    }

    @Test
    void testEncodeChineseCharacters() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "你好",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("%E4%BD%A0%E5%A5%BD", result.result());
    }

    @Test
    void testEncodeJapaneseCharacters() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "こんにちは",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertNotNull(result);
        assertNotNull(result.result());
    }

    @Test
    void testEncodeSpaceUriComponentStyle() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "hello world",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("hello%20world", result.result());
    }

    @Test
    void testEncodeSpaceFormStyle() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "hello world",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.FORM
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("hello+world", result.result());
    }

    @Test
    void testEncodeSpecialCharacters() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "a=b&c=d",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("a%3Db%26c%3Dd", result.result());
    }

    @Test
    void testEncodeSlashAndQuestionMark() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "/path?query=value",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("%2Fpath%3Fquery%3Dvalue", result.result());
    }

    @Test
    void testEncodeEmptyString() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("", result.result());
    }

    @Test
    void testEncodeWhitespaceOnly() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "   ",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("%20%20%20", result.result());
    }

    @Test
    void testDecodeSimpleAscii() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "hello",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.decode(request);

        assertEquals("hello", result.result());
    }

    @Test
    void testDecodeChineseCharacters() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "%E4%BD%A0%E5%A5%BD",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.decode(request);

        assertEquals("你好", result.result());
    }

    @Test
    void testDecodeSpaceUriComponentStyle() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "hello%20world",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.decode(request);

        assertEquals("hello world", result.result());
    }

    @Test
    void testDecodeSpaceFormStyle() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "hello+world",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.FORM
        );

        UrlEncodeDecodeResult result = service.decode(request);

        assertEquals("hello world", result.result());
    }

    @Test
    void testDecodeSpecialCharacters() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "a%3Db%26c%3Dd",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.decode(request);

        assertEquals("a=b&c=d", result.result());
    }

    @Test
    void testDecodeEmptyString() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.decode(request);

        assertEquals("", result.result());
    }

    @Test
    void testDecodeLowercaseHex() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "%e4%bd%a0%e5%a5%bd",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.decode(request);

        assertEquals("你好", result.result());
    }

    @Test
    void testRoundTripSimple() {
        String original = "hello world";

        UrlEncodeDecodeRequest encodeRequest = new UrlEncodeDecodeRequest(
                original,
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );
        UrlEncodeDecodeResult encodeResult = service.encode(encodeRequest);

        UrlEncodeDecodeRequest decodeRequest = new UrlEncodeDecodeRequest(
                encodeResult.result(),
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );
        UrlEncodeDecodeResult decodeResult = service.decode(decodeRequest);

        assertEquals(original, decodeResult.result());
    }

    @Test
    void testRoundTripChinese() {
        String original = "你好世界";

        UrlEncodeDecodeRequest encodeRequest = new UrlEncodeDecodeRequest(
                original,
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );
        UrlEncodeDecodeResult encodeResult = service.encode(encodeRequest);

        UrlEncodeDecodeRequest decodeRequest = new UrlEncodeDecodeRequest(
                encodeResult.result(),
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );
        UrlEncodeDecodeResult decodeResult = service.decode(decodeRequest);

        assertEquals(original, decodeResult.result());
    }

    @Test
    void testRoundTripSpecialCharacters() {
        String original = "a=b&c=d?e=f";

        UrlEncodeDecodeRequest encodeRequest = new UrlEncodeDecodeRequest(
                original,
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );
        UrlEncodeDecodeResult encodeResult = service.encode(encodeRequest);

        UrlEncodeDecodeRequest decodeRequest = new UrlEncodeDecodeRequest(
                encodeResult.result(),
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );
        UrlEncodeDecodeResult decodeResult = service.decode(decodeRequest);

        assertEquals(original, decodeResult.result());
    }

    @Test
    void testRoundTripFormStyle() {
        String original = "hello world";

        UrlEncodeDecodeRequest encodeRequest = new UrlEncodeDecodeRequest(
                original,
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.FORM
        );
        UrlEncodeDecodeResult encodeResult = service.encode(encodeRequest);

        UrlEncodeDecodeRequest decodeRequest = new UrlEncodeDecodeRequest(
                encodeResult.result(),
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.FORM
        );
        UrlEncodeDecodeResult decodeResult = service.decode(decodeRequest);

        assertEquals(original, decodeResult.result());
    }

    @Test
    void testEncodeEmoji() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "Hello 🌍",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertNotNull(result.result());
    }

    @Test
    void testDecodeEmoji() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "Hello%20%F0%9F%8C%8D",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.decode(request);

        assertEquals("Hello 🌍", result.result());
    }

    @Test
    void testProcessWithEncodeAction() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "hello world",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.process(request);

        assertEquals("hello%20world", result.result());
        assertEquals("ENCODE", result.action());
    }

    @Test
    void testProcessWithDecodeAction() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "hello%20world",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.process(request);

        assertEquals("hello world", result.result());
        assertEquals("DECODE", result.action());
    }

    @Test
    void testProcessCaseInsensitiveAction() {
        UrlEncodeDecodeRequest request1 = new UrlEncodeDecodeRequest(
                "test",
                "encode",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );
        UrlEncodeDecodeResult result1 = service.process(request1);
        assertEquals("test", result1.result());

        UrlEncodeDecodeRequest request2 = new UrlEncodeDecodeRequest(
                "test",
                "Encode",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );
        UrlEncodeDecodeResult result2 = service.process(request2);
        assertEquals("test", result2.result());
    }

    @Test
    void testDefaultCharsetIsUtf8() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "你好",
                "ENCODE",
                null,
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("UTF-8", result.charset());
        assertEquals("%E4%BD%A0%E5%A5%BD", result.result());
    }

    @Test
    void testDefaultStyleIsUriComponent() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "hello world",
                "ENCODE",
                "UTF-8",
                null
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals(UrlEncodeStyle.URI_COMPONENT, result.style());
        assertEquals("hello%20world", result.result());
    }

    @Test
    void testEncodePercentSign() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "100%",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("100%25", result.result());
    }

    @Test
    void testDecodePercentSign() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "100%25",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.decode(request);

        assertEquals("100%", result.result());
    }

    @Test
    void testEncodePlusSignUriComponent() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "1+1=2",
                "ENCODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.encode(request);

        assertEquals("1%2B1%3D2", result.result());
    }

    @Test
    void testDecodePlusSignUriComponent() {
        UrlEncodeDecodeRequest request = new UrlEncodeDecodeRequest(
                "1%2B1%3D2",
                "DECODE",
                "UTF-8",
                UrlEncodeStyle.URI_COMPONENT
        );

        UrlEncodeDecodeResult result = service.decode(request);

        assertEquals("1+1=2", result.result());
    }
}
