package com.devtools.strmetrics.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.strmetrics.CharCountMode;
import com.devtools.strmetrics.LineSeparatorMode;
import com.devtools.strmetrics.StringMetricsException;
import com.devtools.strmetrics.StringMetricsRequest;
import com.devtools.strmetrics.StringMetricsResult;
import com.devtools.strmetrics.StringMetricsService;
import com.devtools.strmetrics.TrailingNewlineMode;

class StringMetricsServiceCoreTest {

    private StringMetricsService service;

    @BeforeEach
    void setUp() {
        service = new StringMetricsService();
    }

    @Test
    void testEmptyString() {
        StringMetricsRequest request = StringMetricsRequest.fromText("");
        StringMetricsResult result = service.measure(request);

        assertEquals(0, result.codePointCount());
        assertEquals(0, result.graphemeClusterCount());
        assertEquals(0, result.lineCount());
        assertEquals(0, result.byteCount());
        assertFalse(result.hasTrailingNewline());
    }

    @Test
    void testUtf8SimpleText() {
        StringMetricsRequest request = StringMetricsRequest.fromText("Hello, World!");
        StringMetricsResult result = service.measure(request);

        assertEquals(13, result.codePointCount());
        assertEquals(13, result.graphemeClusterCount());
        assertEquals(1, result.lineCount());
        assertEquals(13, result.byteCount());
    }

    @Test
    void testUtf8ChineseText() {
        StringMetricsRequest request = StringMetricsRequest.fromText("你好世界");
        StringMetricsResult result = service.measure(request);

        assertEquals(4, result.codePointCount());
        assertEquals(4, result.graphemeClusterCount());
        assertEquals(12, result.byteCount());
    }

    @Test
    void testUtf8Emoji() {
        StringMetricsRequest request = StringMetricsRequest.fromText("🎉🎊");
        StringMetricsResult result = service.measure(request);

        assertEquals(2, result.codePointCount());
        assertEquals(2, result.graphemeClusterCount());
        assertEquals(8, result.byteCount());
    }

    @Test
    void testExtendedGraphemeClusters() {
        String familyEmoji = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66";
        StringMetricsRequest request = new StringMetricsRequest(
                familyEmoji,
                null,
                CharCountMode.EXTENDED_GRAPHEME_CLUSTERS,
                null,
                null,
                null,
                null
        );
        StringMetricsResult result = service.measure(request);

        assertTrue(result.codePointCount() > 1);
        assertEquals(1, result.graphemeClusterCount());
    }

    @Test
    void testLineCountLfOnly() {
        String text = "line1\nline2\nline3";
        StringMetricsRequest request = new StringMetricsRequest(
                text,
                LineSeparatorMode.LF_ONLY,
                null,
                TrailingNewlineMode.COUNT_AS_LINE,
                null,
                null,
                null
        );
        StringMetricsResult result = service.measure(request);

        assertEquals(3, result.lineCount());
        assertFalse(result.hasTrailingNewline());
    }

    @Test
    void testLineCountWithTrailingNewline() {
        String text = "line1\nline2\n";
        StringMetricsRequest request = new StringMetricsRequest(
                text,
                LineSeparatorMode.LF_ONLY,
                null,
                TrailingNewlineMode.COUNT_AS_LINE,
                null,
                null,
                null
        );
        StringMetricsResult result = service.measure(request);

        assertEquals(3, result.lineCount());
        assertTrue(result.hasTrailingNewline());
    }

    @Test
    void testLineCountIgnoreTrailing() {
        String text = "line1\nline2\n";
        StringMetricsRequest request = new StringMetricsRequest(
                text,
                LineSeparatorMode.LF_ONLY,
                null,
                TrailingNewlineMode.IGNORE_TRAILING,
                null,
                null,
                null
        );
        StringMetricsResult result = service.measure(request);

        assertEquals(2, result.lineCount());
        assertTrue(result.hasTrailingNewline());
    }

    @Test
    void testLineCountCrlfAsLf() {
        String text = "line1\r\nline2\r\nline3";
        StringMetricsRequest request = new StringMetricsRequest(
                text,
                LineSeparatorMode.CRLF_AS_LF,
                null,
                null,
                null,
                null,
                null
        );
        StringMetricsResult result = service.measure(request);

        assertEquals(3, result.lineCount());
    }

    @Test
    void testLineCountSeparateCrLf() {
        String text = "line1\r\nline2";
        StringMetricsRequest request = new StringMetricsRequest(
                text,
                LineSeparatorMode.SEPARATE_CR_LF,
                null,
                null,
                null,
                null,
                null
        );
        StringMetricsResult result = service.measure(request);

        assertEquals(3, result.lineCount());
    }

    @Test
    void testGbkEncoding() {
        String text = "你好";
        StringMetricsRequest request = StringMetricsRequest.fromText(text, "GBK");
        StringMetricsResult result = service.measure(request);

        assertEquals(2, result.codePointCount());
        assertEquals(4, result.byteCount());
        assertEquals("GBK", result.charsetName());
    }

    @Test
    void testIso88591Encoding() {
        String text = "Hello";
        StringMetricsRequest request = StringMetricsRequest.fromText(text, "ISO-8859-1");
        StringMetricsResult result = service.measure(request);

        assertEquals(5, result.byteCount());
        assertEquals("ISO-8859-1", result.charsetName());
    }

    @Test
    void testNullText() {
        StringMetricsRequest request = new StringMetricsRequest(
                null, null, null, null, null, null, null
        );
        StringMetricsException e = assertThrows(StringMetricsException.class, () -> service.measure(request));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullRequest() {
        StringMetricsException e = assertThrows(StringMetricsException.class, () -> service.measure(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testTextTooLong() {
        String text = "a".repeat(100);
        StringMetricsRequest request = new StringMetricsRequest(
                text, null, null, null, null, 50, null
        );
        StringMetricsException e = assertThrows(StringMetricsException.class, () -> service.measure(request));
        assertEquals("TEXT_TOO_LONG", e.getErrorCode());
    }

    @Test
    void testUnsupportedCharset() {
        StringMetricsRequest request = StringMetricsRequest.fromText("test", "INVALID-CHARSET-12345");
        StringMetricsException e = assertThrows(StringMetricsException.class, () -> service.measure(request));
        assertEquals("UNSUPPORTED_CHARSET", e.getErrorCode());
    }
}
