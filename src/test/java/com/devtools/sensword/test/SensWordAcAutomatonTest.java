package com.devtools.sensword.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.sensword.SensWordAcAutomaton;
import com.devtools.sensword.SensWordException;
import com.devtools.sensword.SensWordHit;

class SensWordAcAutomatonTest {

    @Test
    void testCompileEmptyWordList() {
        SensWordAcAutomaton automaton = SensWordAcAutomaton.compile(Collections.emptyList(), 1000);
        assertNotNull(automaton);
        List<SensWordHit> hits = automaton.match("any text");
        assertTrue(hits.isEmpty());
    }

    @Test
    void testMatchSingleWord() {
        SensWordAcAutomaton automaton = SensWordAcAutomaton.compile(Arrays.asList("test"), 1000);
        List<SensWordHit> hits = automaton.match("this is a test case");
        assertEquals(1, hits.size());
        assertEquals("test", hits.get(0).matchedText());
        assertEquals(10, hits.get(0).startIndex());
        assertEquals(14, hits.get(0).endIndex());
    }

    @Test
    void testMatchMultipleWords() {
        SensWordAcAutomaton automaton = SensWordAcAutomaton.compile(Arrays.asList("he", "she", "his", "hers"), 1000);
        List<SensWordHit> hits = automaton.match("she is his friend");
        assertFalse(hits.isEmpty());
        boolean hasShe = false;
        boolean hasHis = false;
        for (SensWordHit hit : hits) {
            if ("she".equals(hit.matchedText())) hasShe = true;
            if ("his".equals(hit.matchedText())) hasHis = true;
        }
        assertTrue(hasShe);
        assertTrue(hasHis);
    }

    @Test
    void testMatchOverlappingPatterns() {
        SensWordAcAutomaton automaton = SensWordAcAutomaton.compile(Arrays.asList("a", "ab", "abc"), 1000);
        List<SensWordHit> hits = automaton.match("abc");
        assertEquals(3, hits.size());
    }

    @Test
    void testNullTextReturnsEmpty() {
        SensWordAcAutomaton automaton = SensWordAcAutomaton.compile(Arrays.asList("test"), 1000);
        List<SensWordHit> hits = automaton.match(null);
        assertTrue(hits.isEmpty());
    }

    @Test
    void testEmptyTextReturnsEmpty() {
        SensWordAcAutomaton automaton = SensWordAcAutomaton.compile(Arrays.asList("test"), 1000);
        List<SensWordHit> hits = automaton.match("");
        assertTrue(hits.isEmpty());
    }

    @Test
    void testEmptyWordThrowsException() {
        SensWordException ex = assertThrows(SensWordException.class,
                () -> SensWordAcAutomaton.compile(Arrays.asList("valid", ""), 1000));
        assertEquals("INVALID_WORD", ex.getErrorCode());
    }

    @Test
    void testBlankWordThrowsException() {
        SensWordException ex = assertThrows(SensWordException.class,
                () -> SensWordAcAutomaton.compile(Arrays.asList("valid", "   "), 1000));
        assertEquals("INVALID_WORD", ex.getErrorCode());
    }

    @Test
    void testWordCountExceedsLimitThrowsException() {
        SensWordException ex = assertThrows(SensWordException.class, () -> {
            List<String> words = Arrays.asList("a", "b", "c");
            SensWordAcAutomaton.compile(words, 2);
        });
        assertEquals("WORD_COUNT_EXCEEDED", ex.getErrorCode());
    }

    @Test
    void testChineseWordsMatching() {
        SensWordAcAutomaton automaton = SensWordAcAutomaton.compile(Arrays.asList("测试", "例子"), 1000);
        List<SensWordHit> hits = automaton.match("这是一个测试例子");
        assertEquals(2, hits.size());
    }

    @Test
    void testDeterministicMatchingSameInput() {
        SensWordAcAutomaton automaton = SensWordAcAutomaton.compile(
                Arrays.asList("abc", "def", "ghi"), 1000
        );
        String text = "abc def ghi abc";
        List<SensWordHit> first = automaton.match(text);
        List<SensWordHit> second = automaton.match(text);
        assertEquals(first.size(), second.size());
        for (int i = 0; i < first.size(); i++) {
            assertEquals(first.get(i).startIndex(), second.get(i).startIndex());
            assertEquals(first.get(i).endIndex(), second.get(i).endIndex());
            assertEquals(first.get(i).matchedText(), second.get(i).matchedText());
        }
    }
}
