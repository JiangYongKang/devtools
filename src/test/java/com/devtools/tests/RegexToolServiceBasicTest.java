package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.regex.GuardrailConfig;
import com.devtools.regex.HighlightSpan;
import com.devtools.regex.MatchMode;
import com.devtools.regex.MatchResultInfo;
import com.devtools.regex.RegexMatchRequest;
import com.devtools.regex.RegexMatchResult;
import com.devtools.regex.RegexToolException;
import com.devtools.regex.RegexToolService;

class RegexToolServiceBasicTest {

    private RegexToolService service;

    @BeforeEach
    void setUp() {
        service = new RegexToolService();
    }

    @Test
    void testSimpleFindMatch() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("hello world")
                .pattern("hello")
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        assertEquals(1, result.totalMatches());
        assertEquals("hello", result.matches().get(0).value());
    }

    @Test
    void testNoMatch() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("hello world")
                .pattern("xyz")
                .build();
        RegexMatchResult result = service.match(request);
        assertFalse(result.matched());
        assertEquals(0, result.totalMatches());
    }

    @Test
    void testMatchesModeFullMatch() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("hello")
                .pattern("hello")
                .matchMode(MatchMode.MATCHES)
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
    }

    @Test
    void testMatchesModePartialMatchFails() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("hello world")
                .pattern("hello")
                .matchMode(MatchMode.MATCHES)
                .build();
        RegexMatchResult result = service.match(request);
        assertFalse(result.matched());
    }

    @Test
    void testLookingAtMode() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("hello world")
                .pattern("hello")
                .matchMode(MatchMode.LOOKING_AT)
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
    }

    @Test
    void testLookingAtModeFailsIfNotAtStart() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("say hello")
                .pattern("hello")
                .matchMode(MatchMode.LOOKING_AT)
                .build();
        RegexMatchResult result = service.match(request);
        assertFalse(result.matched());
    }

    @Test
    void testPerLineMode() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("hello\nworld\nhello again")
                .pattern("hello")
                .matchMode(MatchMode.PER_LINE)
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        assertEquals(2, result.totalMatches());
    }

    @Test
    void testCaseInsensitiveFlag() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("Hello World")
                .pattern("hello")
                .flags(Pattern.CASE_INSENSITIVE)
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
    }

    @Test
    void testMultilineFlag() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("line1\nline2\nline3")
                .pattern("^line")
                .flags(Pattern.MULTILINE)
                .build();
        RegexMatchResult result = service.match(request);
        assertEquals(3, result.totalMatches());
    }

    @Test
    void testDotallFlag() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("hello\nworld")
                .pattern("hello.world")
                .flags(Pattern.DOTALL)
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
    }

    @Test
    void testUnicodeSupport() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("你好世界")
                .pattern("你好")
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        assertEquals(0, result.matches().get(0).start());
        assertEquals(2, result.matches().get(0).end());
    }

    @Test
    void testEmojiNonBmpCharacters() {
        String emoji = "\uD83D\uDE00";
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("hello " + emoji + " world")
                .pattern(emoji)
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        assertEquals(6, result.matches().get(0).start());
        assertEquals(8, result.matches().get(0).end());
    }

    @Test
    void testPrecompiledPattern() {
        Pattern compiled = Pattern.compile("\\d+");
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("abc123def456")
                .compiledPattern(compiled)
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        assertEquals(2, result.totalMatches());
    }

    @Test
    void testHighlightSpans() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("abc123def456")
                .pattern("\\d+")
                .build();
        RegexMatchResult result = service.match(request);
        List<HighlightSpan> spans = result.highlightSpans();
        assertEquals(2, spans.size());
        assertEquals(3, spans.get(0).start());
        assertEquals(6, spans.get(0).end());
        assertEquals(9, spans.get(1).start());
        assertEquals(12, spans.get(1).end());
    }

    @Test
    void testIncludeLineCol() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("line1\nline2\nhello")
                .pattern("hello")
                .includeLineCol(true)
                .build();
        RegexMatchResult result = service.match(request);
        MatchResultInfo match = result.matches().get(0);
        assertNotNull(match.startLineCol());
        assertEquals(3, match.startLineCol().line());
        assertEquals(1, match.startLineCol().column());
    }

    @Test
    void testNormalizeNewlines() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("line1\r\nline2\rline3")
                .pattern("line\\d+")
                .matchMode(MatchMode.PER_LINE)
                .normalizeNewlines(true)
                .build();
        RegexMatchResult result = service.match(request);
        assertEquals(3, result.totalMatches());
    }

    @Test
    void testMaxMatchesLimit() {
        GuardrailConfig config = GuardrailConfig.defaultConfig().withMaxMatches(2);
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("a a a a a")
                .pattern("a")
                .guardrailConfig(config)
                .build();
        RegexToolException exception = assertThrows(RegexToolException.class, () -> service.match(request));
        assertEquals("TOO_MANY_MATCHES", exception.getErrorCode());
    }

    @Test
    void testNullInputThrowsException() {
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.match(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullInputStringThrowsException() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input(null)
                .pattern("test")
                .build();
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.match(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullPatternThrowsException() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("test")
                .pattern(null)
                .build();
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.match(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testInvalidPatternThrowsException() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("test")
                .pattern("[invalid")
                .build();
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.match(request));
        assertEquals("INVALID_PATTERN", exception.getErrorCode());
    }

    @Test
    void testInputTooLarge() {
        GuardrailConfig config = GuardrailConfig.defaultConfig().withMaxInputLength(5);
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("too long string")
                .pattern("test")
                .guardrailConfig(config)
                .build();
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.match(request));
        assertEquals("INPUT_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testPatternTooLarge() {
        GuardrailConfig config = GuardrailConfig.defaultConfig().withMaxPatternLength(5);
        String longPattern = "a".repeat(10);
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("test")
                .pattern(longPattern)
                .guardrailConfig(config)
                .build();
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.match(request));
        assertEquals("PATTERN_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testTestMethod() {
        assertTrue(service.test("hello world", "hello"));
        assertFalse(service.test("hello world", "xyz"));
    }

    @Test
    void testCompileMethod() {
        assertDoesNotThrow(() -> service.compile("\\d+", 0));
    }

    @Test
    void testCompileInvalidPattern() {
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.compile("[invalid", 0));
        assertEquals("INVALID_PATTERN", exception.getErrorCode());
    }

    @Test
    void testEmptyInput() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("")
                .pattern("")
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
    }
}
