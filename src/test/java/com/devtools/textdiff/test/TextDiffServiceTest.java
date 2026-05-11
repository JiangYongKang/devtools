package com.devtools.textdiff.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.textdiff.DiffGranularity;
import com.devtools.textdiff.DiffOptions;
import com.devtools.textdiff.DiffRequest;
import com.devtools.textdiff.DiffResult;
import com.devtools.textdiff.DiffSegment;
import com.devtools.textdiff.TextDiffException;
import com.devtools.textdiff.TextDiffService;

class TextDiffServiceTest {

    private TextDiffService service;

    @BeforeEach
    void setUp() {
        service = new TextDiffService();
    }

    @Test
    void testSimpleEqual() {
        String text = "line1\nline2\nline3";
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(text, text, options);
        DiffResult result = service.diff(request);

        assertFalse(result.hasDifferences());
        assertEquals(3, result.totalSegments());
        assertEquals(0, result.deleteCount());
        assertEquals(0, result.insertCount());
        assertNotNull(result.segments());
        assertEquals(3, result.segments().size());
    }

    @Test
    void testSingleLineReplacement() {
        String leftText = "line1\noldline\nline3";
        String rightText = "line1\nnewline\nline3";
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
        assertEquals(1, result.deleteCount());
        assertEquals(1, result.insertCount());

        boolean foundDelete = false;
        boolean foundInsert = false;
        for (DiffSegment seg : result.segments()) {
            if ("oldline\n".equals(seg.content()) && seg.operation().name().equals("DELETE")) {
                foundDelete = true;
            }
            if ("newline\n".equals(seg.content()) && seg.operation().name().equals("INSERT")) {
                foundInsert = true;
            }
        }
        assertTrue(foundDelete);
        assertTrue(foundInsert);
    }

    @Test
    void testOneEmptyOneNonEmpty() {
        String leftText = "line1\nline2";
        String rightText = "";
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
        assertEquals(1, result.deleteCount());
        assertEquals(0, result.insertCount());
        assertEquals(1, result.totalSegments());
    }

    @Test
    void testBothEmpty() {
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest("", "", options);
        DiffResult result = service.diff(request);

        assertFalse(result.hasDifferences());
        assertEquals(0, result.totalSegments());
        assertEquals(0, result.deleteCount());
        assertEquals(0, result.insertCount());
    }

    @Test
    void testOnlyRightEmpty() {
        String leftText = "only left";
        String rightText = "";
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
        assertEquals(1, result.deleteCount());
        assertEquals(0, result.insertCount());
    }

    @Test
    void testOnlyLeftEmpty() {
        String leftText = "";
        String rightText = "only right";
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
        assertEquals(0, result.deleteCount());
        assertEquals(1, result.insertCount());
    }

    @Test
    void testWordGranularity() {
        String leftText = "the quick brown fox";
        String rightText = "the slow brown dog";
        DiffOptions options = new DiffOptions(DiffGranularity.WORD, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
        assertEquals(2, result.deleteCount());
        assertEquals(2, result.insertCount());
    }

    @Test
    void testNewlineNormalization() {
        String leftText = "line1\r\nline2\rline3";
        String rightText = "line1\nline2\nline3";
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertFalse(result.hasDifferences());
        assertEquals(3, result.totalSegments());
    }

    @Test
    void testNewlineNotNormalized() {
        String leftText = "line1\r\nline2";
        String rightText = "line1\nline2";
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, false);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
    }

    @Test
    void testIgnoreWhitespace() {
        String leftText = "hello   world";
        String rightText = "hello world";
        DiffOptions options = new DiffOptions(DiffGranularity.WORD, true, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertFalse(result.hasDifferences());
    }

    @Test
    void testNullLeftTextThrowsException() {
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(null, "text", options);
        TextDiffException exception = assertThrows(TextDiffException.class,
                () -> service.diff(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullRightTextThrowsException() {
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest("text", null, options);
        TextDiffException exception = assertThrows(TextDiffException.class,
                () -> service.diff(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullRequestThrowsException() {
        TextDiffException exception = assertThrows(TextDiffException.class,
                () -> service.diff(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testInputTooLarge() {
        String large = "a".repeat(60 * 1024);
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(large, large, options);
        TextDiffException exception = assertThrows(TextDiffException.class,
                () -> service.diff(request));
        assertEquals("INPUT_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testMultipleLineInsertion() {
        String leftText = "line1\nline4";
        String rightText = "line1\nline2\nline3\nline4";
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
        assertEquals(0, result.deleteCount());
        assertEquals(1, result.insertCount());
    }

    @Test
    void testMultipleLineDeletion() {
        String leftText = "line1\nline2\nline3\nline4";
        String rightText = "line1\nline4";
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
        assertEquals(1, result.deleteCount());
        assertEquals(0, result.insertCount());
    }

    @Test
    void testSegmentPositions() {
        String leftText = "abc";
        String rightText = "axc";
        DiffOptions options = new DiffOptions(DiffGranularity.WORD, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
        for (DiffSegment seg : result.segments()) {
            assertTrue(seg.leftStartIndex() <= seg.leftEndIndex());
            assertTrue(seg.rightStartIndex() <= seg.rightEndIndex());
        }
    }

    @Test
    void testChineseCharacters() {
        String leftText = "你好世界";
        String rightText = "你好中国";
        DiffOptions options = new DiffOptions(DiffGranularity.WORD, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
        assertTrue(result.deleteCount() > 0);
        assertTrue(result.insertCount() > 0);
    }

    @Test
    void testWhitespaceOnlyLines() {
        String leftText = "line1\n   \nline3";
        String rightText = "line1\n\nline3";
        DiffOptions options = new DiffOptions(DiffGranularity.LINE, false, true);
        DiffRequest request = new DiffRequest(leftText, rightText, options);
        DiffResult result = service.diff(request);

        assertTrue(result.hasDifferences());
    }

    @Test
    void testOptionsDefaults() {
        String leftText = "a\nb";
        String rightText = "a\nb";
        DiffRequest request = new DiffRequest(leftText, rightText, null);
        DiffResult result = service.diff(request);

        assertFalse(result.hasDifferences());
    }
}
