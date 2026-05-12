package com.devtools.hextext.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.hextext.HexTextDecodeRequest;
import com.devtools.hextext.HexTextEncodeRequest;
import com.devtools.hextext.HexTextException;
import com.devtools.hextext.HexTextService;

class HexTextServiceErrorTest {

    private HexTextService service;

    @BeforeEach
    void setUp() {
        service = new HexTextService();
    }

    @Test
    void testEncodeNullRequest() {
        HexTextException ex = assertThrows(HexTextException.class, () -> service.encode(null));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testEncodeNullText() {
        HexTextEncodeRequest request = new HexTextEncodeRequest(null, null, null, null);
        HexTextException ex = assertThrows(HexTextException.class, () -> service.encode(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testEncodeEmptyText() {
        HexTextEncodeRequest request = HexTextEncodeRequest.withDefaults("");
        HexTextException ex = assertThrows(HexTextException.class, () -> service.encode(request));
        assertEquals("EMPTY_INPUT", ex.getErrorCode());
    }

    @Test
    void testEncodeInputTooLarge() {
        String large = "A".repeat(2000);
        HexTextEncodeRequest request = new HexTextEncodeRequest(large, null, null, 1);
        HexTextException ex = assertThrows(HexTextException.class, () -> service.encode(request));
        assertEquals("INPUT_TOO_LARGE", ex.getErrorCode());
    }

    @Test
    void testDecodeNullRequest() {
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(null));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testDecodeNullHexString() {
        HexTextDecodeRequest request = new HexTextDecodeRequest(null, null, null, null, null);
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testDecodeEmptyHexString() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("");
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("EMPTY_INPUT", ex.getErrorCode());
    }

    @Test
    void testDecodeInvalidHexCharLowerCase() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("48656c6g6f");
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("INVALID_HEX_CHAR", ex.getErrorCode());
    }

    @Test
    void testDecodeInvalidHexCharUpperCase() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("48656C6G6F");
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("INVALID_HEX_CHAR", ex.getErrorCode());
    }

    @Test
    void testDecodeInvalidHexCharAtBeginning() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("xx48656c6c6f");
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("INVALID_HEX_CHAR", ex.getErrorCode());
    }

    @Test
    void testDecodeInvalidHexCharAtEnd() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("48656c6c6fxx");
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("INVALID_HEX_CHAR", ex.getErrorCode());
    }

    @Test
    void testDecodeOddLengthRejected() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("48656c6c6");
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("ODD_LENGTH_REJECTED", ex.getErrorCode());
    }

    @Test
    void testDecodeInputTooLarge() {
        String large = "41".repeat(2000);
        HexTextDecodeRequest request = new HexTextDecodeRequest(large, null, null, null, 1);
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("INPUT_TOO_LARGE", ex.getErrorCode());
    }

    @Test
    void testDecodeInvalidUtf8StrictMode() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("e4bda080");
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("UTF8_DECODE_FAILED", ex.getErrorCode());
    }

    @Test
    void testDecodeInvalidUtf8Continuation() {
        HexTextDecodeRequest request = HexTextDecodeRequest.withDefaults("c328");
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("UTF8_DECODE_FAILED", ex.getErrorCode());
    }

    @Test
    void testDecodeInvalidSeparatorOption() {
        HexTextDecodeRequest request = new HexTextDecodeRequest(
                "48656c6c6f",
                "INVALID_SEP",
                null,
                null,
                null
        );
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("INVALID_SEPARATOR", ex.getErrorCode());
    }

    @Test
    void testDecodeSeparatorNotAllowed() {
        HexTextDecodeRequest request = new HexTextDecodeRequest(
                "48 65 6c 6c 6f",
                "HYPHEN",
                null,
                null,
                null
        );
        HexTextException ex = assertThrows(HexTextException.class, () -> service.decode(request));
        assertEquals("INVALID_HEX_CHAR", ex.getErrorCode());
    }
}
