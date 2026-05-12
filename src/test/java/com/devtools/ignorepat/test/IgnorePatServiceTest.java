package com.devtools.ignorepat.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.ignorepat.IgnorePatException;
import com.devtools.ignorepat.IgnorePatExplainRequest;
import com.devtools.ignorepat.IgnorePatExplainResult;
import com.devtools.ignorepat.IgnorePatService;
import com.devtools.ignorepat.PatternExplanation;

class IgnorePatServiceTest {

    private final IgnorePatService service = new IgnorePatService();

    @Test
    void testBasicIncludeExcludePatterns() {
        List<String> patterns = List.of(
                "*.log",
                "!important.log",
                "build/",
                "/config/secrets.txt"
        );
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);
        IgnorePatExplainResult result = service.explain(request);

        assertNotNull(result);
        assertEquals(4, result.totalPatterns());
        assertEquals(4, result.supportedCount());
        assertEquals(0, result.unsupportedCount());

        PatternExplanation p1 = result.explanations().get(0);
        assertEquals("*.log", p1.pattern());
        assertEquals(0, p1.index());
        assertTrue(p1.supported());
        assertFalse(p1.isNegation());
        assertFalse(p1.isDirectoryOnly());
        assertEquals("忽略", p1.effect());

        PatternExplanation p2 = result.explanations().get(1);
        assertEquals("!important.log", p2.pattern());
        assertEquals(1, p2.index());
        assertTrue(p2.isNegation());
        assertEquals("取消忽略", p2.effect());

        PatternExplanation p3 = result.explanations().get(2);
        assertEquals("build/", p3.pattern());
        assertEquals(2, p3.index());
        assertTrue(p3.isDirectoryOnly());

        PatternExplanation p4 = result.explanations().get(3);
        assertEquals("/config/secrets.txt", p4.pattern());
        assertEquals(3, p4.index());
        assertFalse(p4.isDirectoryOnly());
    }

    @Test
    void testSingleStarVsDoubleStar() {
        List<String> patterns = List.of(
                "*.txt",
                "**/*.txt",
                "foo/*/bar",
                "foo/**/bar"
        );
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);
        IgnorePatExplainResult result = service.explain(request);

        assertEquals(4, result.totalPatterns());

        PatternExplanation p1 = result.explanations().get(0);
        assertTrue(p1.detail().contains("单个路径段内匹配"));

        PatternExplanation p2 = result.explanations().get(1);
        assertTrue(p2.detail().contains("跨路径段匹配"));

        PatternExplanation p3 = result.explanations().get(2);
        assertTrue(p3.detail().contains("单个路径段内匹配"));

        PatternExplanation p4 = result.explanations().get(3);
        assertTrue(p4.detail().contains("跨路径段匹配"));
    }

    @Test
    void testCommentPattern() {
        List<String> patterns = List.of("# This is a comment", "*.jar");
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);
        IgnorePatExplainResult result = service.explain(request);

        assertEquals(2, result.totalPatterns());
        PatternExplanation comment = result.explanations().get(0);
        assertTrue(comment.supported());
        assertEquals("注释", comment.effect());
    }

    @Test
    void testEmptyPatternList() {
        List<String> patterns = List.of();
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);
        IgnorePatExplainResult result = service.explain(request);

        assertNotNull(result);
        assertEquals(0, result.totalPatterns());
        assertEquals(0, result.supportedCount());
        assertEquals(0, result.unsupportedCount());
        assertEquals(0, result.explanations().size());
    }

    @Test
    void testUnsupportedPattern() {
        List<String> patterns = List.of("[abc].txt", "*.log");
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);
        IgnorePatExplainResult result = service.explain(request);

        assertEquals(2, result.totalPatterns());
        assertEquals(1, result.supportedCount());
        assertEquals(1, result.unsupportedCount());

        PatternExplanation p1 = result.explanations().get(0);
        assertFalse(p1.supported());
        assertNotNull(p1.unsupportedReason());

        PatternExplanation p2 = result.explanations().get(1);
        assertTrue(p2.supported());
        assertNull(p2.unsupportedReason());
    }

    @Test
    void testInvalidEscapeThrowsException() {
        List<String> patterns = List.of("file\\x.txt");
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);

        IgnorePatException exception = assertThrows(IgnorePatException.class, () -> service.explain(request));
        assertEquals("INVALID_ESCAPE", exception.getErrorCode());
        assertEquals(0, exception.getPatternIndex());
    }

    @Test
    void testConsecutiveNegationsLimitExceeded() {
        List<String> patterns = List.of("!a", "!b", "!c");
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);

        IgnorePatException exception = assertThrows(IgnorePatException.class, () -> service.explain(request));
        assertEquals("NEGATION_LIMIT_EXCEEDED", exception.getErrorCode());
        assertEquals(2, exception.getPatternIndex());
    }

    @Test
    void testTooManyPatternsThrowsException() {
        List<String> patterns = java.util.stream.Stream.generate(() -> "*.txt")
                .limit(201)
                .toList();
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);

        IgnorePatException exception = assertThrows(IgnorePatException.class, () -> service.explain(request));
        assertEquals("TOO_MANY_PATTERNS", exception.getErrorCode());
    }

    @Test
    void testPatternTooLongThrowsException() {
        String longPattern = "a".repeat(600);
        List<String> patterns = List.of("*.txt", longPattern);
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);

        IgnorePatException exception = assertThrows(IgnorePatException.class, () -> service.explain(request));
        assertEquals("PATTERN_TOO_LONG", exception.getErrorCode());
        assertEquals(1, exception.getPatternIndex());
    }

    @Test
    void testCustomLimits() {
        List<String> patterns = List.of("*.txt", "*.log");
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(
                patterns,
                1,
                null
        );

        IgnorePatException exception = assertThrows(IgnorePatException.class, () -> service.explain(request));
        assertEquals("TOO_MANY_PATTERNS", exception.getErrorCode());
    }

    @Test
    void testNullInputThrowsException() {
        IgnorePatException exception = assertThrows(IgnorePatException.class, () -> service.explain(new IgnorePatExplainRequest(null)));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testDeterministicOutput() {
        List<String> patterns = List.of("*.log", "!important.log", "build/");
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);

        IgnorePatExplainResult result1 = service.explain(request);
        IgnorePatExplainResult result2 = service.explain(request);

        assertEquals(result1.totalPatterns(), result2.totalPatterns());
        assertEquals(result1.explanations().size(), result2.explanations().size());

        for (int i = 0; i < result1.explanations().size(); i++) {
            assertEquals(result1.explanations().get(i).pattern(), result2.explanations().get(i).pattern());
            assertEquals(result1.explanations().get(i).effect(), result2.explanations().get(i).effect());
            assertEquals(result1.explanations().get(i).detail(), result2.explanations().get(i).detail());
        }
    }

    @Test
    void testEscapedSpecialCharacters() {
        List<String> patterns = List.of("\\!important.txt", "\\#comment.txt");
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);
        IgnorePatExplainResult result = service.explain(request);

        assertEquals(2, result.totalPatterns());
        assertTrue(result.explanations().get(0).supported());
        assertTrue(result.explanations().get(1).supported());
    }

    @Test
    void testQuestionMarkPattern() {
        List<String> patterns = List.of("test?.txt");
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);
        IgnorePatExplainResult result = service.explain(request);

        assertEquals(1, result.totalPatterns());
        PatternExplanation p = result.explanations().get(0);
        assertTrue(p.detail().contains("匹配单个字符"));
    }

    @Test
    void testEmptyPatternItem() {
        List<String> patterns = List.of("", "*.log", "  ");
        IgnorePatExplainRequest request = new IgnorePatExplainRequest(patterns);
        IgnorePatExplainResult result = service.explain(request);

        assertEquals(3, result.totalPatterns());
        assertEquals(1, result.supportedCount());
        assertEquals(2, result.unsupportedCount());

        assertFalse(result.explanations().get(0).supported());
        assertTrue(result.explanations().get(1).supported());
        assertFalse(result.explanations().get(2).supported());
    }
}
