package com.devtools.hextext.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.hextext.HexTextDecodeRequest;
import com.devtools.hextext.HexTextEncodeRequest;
import com.devtools.hextext.HexTextResult;
import com.devtools.hextext.HexTextService;

class HexTextServiceSuccessTest {

    private HexTextService service;

    @BeforeEach
    void setUp() {
        service = new HexTextService();
    }

    @Test
    void testEncodeBasicAscii() {
        HexTextEncodeRequest request = HexTextEncodeRequest.withDefaults("Hello");
        HexTextResult result = service.encode(request);

        assertEquals("48656c6c6f", result.output());
        assertEquals(5, result.inputBytes());
        assertEquals(10, result.outputBytes());
        assertEquals(HexTextResult.Mode.ENCODE, result.mode());
    }

    @Test
    void testEncodeWithUpperCase() {
        HexTextEncodeRequest request = new HexTextEncodeRequest("Hello", null, "UPPER", null);
        HexTextResult result = service.encode(request);

        assertEquals("48656C6C6F", result.output());
    }

    @Test
    void testEncodeWithSpaceSeparator() {
        HexTextEncodeRequest request = new HexTextEncodeRequest("AB", "SPACE", null, null);
        HexTextResult result = service.encode(request);

        assertEquals("41 42", result.output());
    }

    @Test
    void testEncodeWithColonSeparator() {
        HexTextEncodeRequest request = new HexTextEncodeRequest("AB", "COLON", null, null);
        HexTextResult result = service.encode(request);

        assertEquals("41:42", result.output());
    }

    @Test
    void testEncodeUtf8Chinese() {
        HexTextEncodeRequest request = HexTextEncodeRequest.withDefaults("你好");
        HexTextResult result = service.encode(request);

        String expected = "e4bda0e5a5bd";
        assertEquals(expected, result.output());
        assertEquals(6, result.inputBytes());
    }

    @Test
    void testEncodeUtf8Emoji() {
        HexTextEncodeRequest request = HexTextEncodeRequest.withDefaults("A🌍B");
        HexTextResult result = service.encode(request);

        assertTrue(result.output().endsWith("42"));
        assertTrue(result.inputBytes() > 3);
    }

    @Test
    void testDecodeBasicAscii() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("48656c6c6f");
        HexTextResult result = service.decode(request);

        assertEquals("Hello", result.output());
        assertEquals(5, result.outputBytes());
        assertEquals(HexTextResult.Mode.DECODE, result.mode());
    }

    @Test
    void testDecodeUpperCase() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("48656C6C6F");
        HexTextResult result = service.decode(request);

        assertEquals("Hello", result.output());
    }

    @Test
    void testDecodeWithSpaceSeparator() {
        HexTextDecodeRequest request = new HexTextDecodeRequest(
                "48 65 6c 6c 6f",
                "SPACE",
                null,
                null,
                null
        );
        HexTextResult result = service.decode(request);

        assertEquals("Hello", result.output());
    }

    @Test
    void testDecodeWithMultipleSeparators() {
        HexTextDecodeRequest request = new HexTextDecodeRequest(
                "48-65-6c-6c-6f",
                "HYPHEN",
                null,
                null,
                null
        );
        HexTextResult result = service.decode(request);

        assertEquals("Hello", result.output());
    }

    @Test
    void testDecodeUtf8Chinese() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("e4bda0e5a5bd");
        HexTextResult result = service.decode(request);

        assertEquals("你好", result.output());
    }

    @Test
    void testDecodeOddLengthPadLeft() {
        HexTextDecodeRequest request = new HexTextDecodeRequest(
                "a6c6c6f",
                null,
                "PAD_ZERO_LEFT",
                null,
                null
        );
        HexTextResult result = service.decode(request);

        assertEquals(4, result.inputBytes());
    }

    @Test
    void testDecodeOddLengthPadRight() {
        HexTextDecodeRequest request = new HexTextDecodeRequest(
                "48656c",
                null,
                "PAD_ZERO_RIGHT",
                null,
                null
        );
        HexTextResult result = service.decode(request);

        assertEquals(3, result.inputBytes());
    }

    @Test
    void testDecodeWithReplaceMode() {
        HexTextDecodeRequest request = new HexTextDecodeRequest(
                "e4bda080",
                null,
                null,
                "REPLACE",
                null
        );
        HexTextResult result = service.decode(request);

        assertTrue(result.usedReplacement());
    }

    @Test
    void testEncodeOutputDeterministic() {
        HexTextEncodeRequest request = HexTextEncodeRequest.withDefaults("Test123!@#");
        HexTextResult result1 = service.encode(request);
        HexTextResult result2 = service.encode(request);

        assertEquals(result1.output(), result2.output());
    }

    @Test
    void testDecodeOutputDeterministic() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("54657374313233");
        HexTextResult result1 = service.decode(request);
        HexTextResult result2 = service.decode(request);

        assertEquals(result1.output(), result2.output());
    }

    @Test
    void testRoundTripAscii() {
        String original = "Hello, World! 123";
        HexTextEncodeRequest encodeRequest = HexTextEncodeRequest.withDefaults(original);
        HexTextResult encodeResult = service.encode(encodeRequest);

        HexTextDecodeRequest decodeRequest = HexTextDecodeRequest.withDefaults(encodeResult.output());
        HexTextResult decodeResult = service.decode(decodeRequest);

        assertEquals(original, decodeResult.output());
    }

    @Test
    void testRoundTripUtf8() {
        String original = "你好，世界！";
        HexTextEncodeRequest encodeRequest = HexTextEncodeRequest.withDefaults(original);
        HexTextResult encodeResult = service.encode(encodeRequest);

        HexTextDecodeRequest decodeRequest = HexTextDecodeRequest.withDefaults(encodeResult.output());
        HexTextResult decodeResult = service.decode(decodeRequest);

        assertEquals(original, decodeResult.output());
    }

    @Test
    void testGetDefaultMaxInputKb() {
        assertEquals(1024, HexTextService.getDefaultMaxInputKb());
    }
}
