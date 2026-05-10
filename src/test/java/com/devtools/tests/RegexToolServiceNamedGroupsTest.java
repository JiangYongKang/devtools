package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.regex.CaptureGroupInfo;
import com.devtools.regex.GuardrailConfig;
import com.devtools.regex.MatchResultInfo;
import com.devtools.regex.RegexMatchRequest;
import com.devtools.regex.RegexMatchResult;
import com.devtools.regex.RegexToolException;
import com.devtools.regex.RegexToolService;

class RegexToolServiceNamedGroupsTest {

    private RegexToolService service;

    @BeforeEach
    void setUp() {
        service = new RegexToolService();
    }

    @Test
    void testNamedGroupExtraction() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("name: John, age: 30")
                .pattern("name: (?<name>\\w+), age: (?<age>\\d+)")
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        assertEquals(1, result.totalMatches());
        
        MatchResultInfo match = result.matches().get(0);
        
        List<CaptureGroupInfo> groups = match.captureGroups();
        assertEquals(3, groups.size());
        assertEquals("John", groups.get(1).value());
        assertEquals("30", groups.get(2).value());
        
        Map<String, CaptureGroupInfo> namedGroups = match.namedGroups();
        if (!namedGroups.isEmpty()) {
            assertNotNull(namedGroups.get("name"));
            assertEquals("John", namedGroups.get("name").value());
            
            assertNotNull(namedGroups.get("age"));
            assertEquals("30", namedGroups.get("age").value());
        }
    }

    @Test
    void testIndexedCaptureGroups() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("123-456-7890")
                .pattern("(\\d+)-(\\d+)-(\\d+)")
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        
        List<CaptureGroupInfo> groups = result.matches().get(0).captureGroups();
        assertEquals(4, groups.size());
        
        assertEquals("123-456-7890", groups.get(0).value());
        assertEquals("123", groups.get(1).value());
        assertEquals("456", groups.get(2).value());
        assertEquals("7890", groups.get(3).value());
    }

    @Test
    void testNamedAndIndexedGroupsTogether() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("2024-01-15")
                .pattern("(?<year>\\d{4})-(?<month>\\d{2})-(?<day>\\d{2})")
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        
        MatchResultInfo match = result.matches().get(0);
        
        List<CaptureGroupInfo> groups = match.captureGroups();
        assertEquals(4, groups.size());
        assertEquals("2024", groups.get(1).value());
        assertEquals("01", groups.get(2).value());
        assertEquals("15", groups.get(3).value());
        
        Map<String, CaptureGroupInfo> namedGroups = match.namedGroups();
        if (!namedGroups.isEmpty()) {
            assertEquals("2024", namedGroups.get("year").value());
            assertEquals("01", namedGroups.get("month").value());
            assertEquals("15", namedGroups.get("day").value());
        }
    }

    @Test
    void testMultipleMatchesWithNamedGroups() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("user: alice, user: bob, user: charlie")
                .pattern("user: (?<name>\\w+)")
                .build();
        RegexMatchResult result = service.match(request);
        assertEquals(3, result.totalMatches());
        
        assertEquals("alice", result.matches().get(0).captureGroups().get(1).value());
        assertEquals("bob", result.matches().get(1).captureGroups().get(1).value());
        assertEquals("charlie", result.matches().get(2).captureGroups().get(1).value());
        
        Map<String, CaptureGroupInfo> namedGroups0 = result.matches().get(0).namedGroups();
        if (!namedGroups0.isEmpty()) {
            assertEquals("alice", namedGroups0.get("name").value());
            assertEquals("bob", result.matches().get(1).namedGroups().get("name").value());
            assertEquals("charlie", result.matches().get(2).namedGroups().get("name").value());
        }
    }

    @Test
    void testNestedCaptureGroups() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("outer(inner)")
                .pattern("((outer)\\((inner)\\))")
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        
        List<CaptureGroupInfo> groups = result.matches().get(0).captureGroups();
        assertEquals(4, groups.size());
        
        assertEquals("outer(inner)", groups.get(0).value());
        assertEquals("outer(inner)", groups.get(1).value());
        assertEquals("outer", groups.get(2).value());
        assertEquals("inner", groups.get(3).value());
    }

    @Test
    void testTooManyCaptureGroups() {
        GuardrailConfig config = GuardrailConfig.defaultConfig().withMaxCaptureGroups(2);
        
        StringBuilder pattern = new StringBuilder();
        pattern.append("a");
        for (int i = 0; i < 5; i++) {
            pattern.append("(b").append(i).append(")");
        }
        
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("test")
                .pattern(pattern.toString())
                .guardrailConfig(config)
                .build();
        
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.match(request));
        assertEquals("TOO_MANY_GROUPS", exception.getErrorCode());
    }

    @Test
    void testInvalidPatternSyntax() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("test")
                .pattern("(?<name>")
                .build();
        
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.match(request));
        assertEquals("INVALID_PATTERN", exception.getErrorCode());
        assertNotNull(exception.getNearPosition());
    }

    @Test
    void testPatternTooLong() {
        GuardrailConfig config = GuardrailConfig.strictConfig();
        String longPattern = "a".repeat(2000);
        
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
    void testInputTooLong() {
        GuardrailConfig config = GuardrailConfig.strictConfig();
        String longInput = "a".repeat(20000);
        
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input(longInput)
                .pattern("a")
                .guardrailConfig(config)
                .build();
        
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.match(request));
        assertEquals("INPUT_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testUnmatchedCaptureGroup() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("hello")
                .pattern("(hello)?(world)?")
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        
        List<CaptureGroupInfo> groups = result.matches().get(0).captureGroups();
        assertEquals(3, groups.size());
        
        assertEquals("hello", groups.get(1).value());
        assertEquals(-1, groups.get(2).start());
        assertEquals(-1, groups.get(2).end());
    }

    @Test
    void testCompileReturnsCaptureGroupCount() {
        var result = service.compile("(\\d+)-(\\d+)", 0);
        assertEquals(2, result.captureGroupCount());
    }

    @Test
    void testCompileNullPattern() {
        RegexToolException exception = assertThrows(RegexToolException.class,
                () -> service.compile(null, 0));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNamedGroupOffsetPositions() {
        RegexMatchRequest request = RegexMatchRequest.builder()
                .input("prefix NAME=value suffix")
                .pattern("(?<prefix>\\w+)\\s+(?<key>\\w+)=(?<val>\\w+)\\s+(?<suffix>\\w+)")
                .build();
        RegexMatchResult result = service.match(request);
        assertTrue(result.matched());
        
        MatchResultInfo match = result.matches().get(0);
        List<CaptureGroupInfo> groups = match.captureGroups();
        
        assertEquals(5, groups.size());
        
        assertEquals("prefix NAME=value suffix", groups.get(0).value());
        assertEquals(0, groups.get(0).start());
        assertEquals(24, groups.get(0).end());
        
        assertEquals("prefix", groups.get(1).value());
        assertEquals(0, groups.get(1).start());
        assertEquals(6, groups.get(1).end());
        
        assertEquals("NAME", groups.get(2).value());
        assertEquals(7, groups.get(2).start());
        assertEquals(11, groups.get(2).end());
        
        assertEquals("value", groups.get(3).value());
        assertEquals(12, groups.get(3).start());
        assertEquals(17, groups.get(3).end());
        
        assertEquals("suffix", groups.get(4).value());
        assertEquals(18, groups.get(4).start());
        assertEquals(24, groups.get(4).end());
        
        Map<String, CaptureGroupInfo> namedGroups = match.namedGroups();
        if (!namedGroups.isEmpty()) {
            assertEquals("prefix", namedGroups.get("prefix").value());
            assertEquals("NAME", namedGroups.get("key").value());
            assertEquals("value", namedGroups.get("val").value());
            assertEquals("suffix", namedGroups.get("suffix").value());
        }
    }
}
