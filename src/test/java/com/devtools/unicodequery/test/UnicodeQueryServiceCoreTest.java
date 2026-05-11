package com.devtools.unicodequery.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.unicodequery.UnicodeQueryRequest;
import com.devtools.unicodequery.UnicodeQueryResult;
import com.devtools.unicodequery.UnicodeQueryService;

class UnicodeQueryServiceCoreTest {

    private UnicodeQueryService service;

    @BeforeEach
    void setUp() {
        service = new UnicodeQueryService();
    }

    @Test
    void testQueryByCodepointBasicLatin() {
        UnicodeQueryResult result = service.queryByCodepoint(65);
        
        assertEquals(65, result.codepoint());
        assertEquals("U+0041", result.hexCodepoint());
        assertEquals("A", result.character());
        assertEquals("LATIN CAPITAL LETTER A", result.name());
        assertEquals("UPPERCASE_LETTER", result.category());
        assertEquals("BASIC_LATIN", result.block());
        assertFalse(result.isSurrogate());
    }

    @Test
    void testQueryByCodepointCJK() {
        UnicodeQueryResult result = service.queryByCodepoint(0x4E2D);
        
        assertEquals(0x4E2D, result.codepoint());
        assertEquals("U+4E2D", result.hexCodepoint());
        assertEquals("中", result.character());
        assertTrue(result.name().contains("CJK"));
    }

    @Test
    void testQueryByCharacterBasic() {
        UnicodeQueryResult result = service.queryByCharacter("A");
        
        assertEquals(65, result.codepoint());
        assertEquals("LATIN CAPITAL LETTER A", result.name());
    }

    @Test
    void testQueryByCharacterCJK() {
        UnicodeQueryResult result = service.queryByCharacter("中");
        
        assertEquals(0x4E2D, result.codepoint());
        assertTrue(result.name().contains("CJK"));
    }

    @Test
    void testQueryBySurrogatePairEmoji() {
        int highSurrogate = 0xD83D;
        int lowSurrogate = 0xDE0A;
        
        UnicodeQueryResult result = service.queryBySurrogatePair(highSurrogate, lowSurrogate);
        
        assertEquals(0x1F60A, result.codepoint());
        assertEquals("U+1F60A", result.hexCodepoint());
        assertEquals("😊", result.character());
        assertTrue(result.name().contains("SMILING"));
        assertTrue(result.isSurrogate());
        assertEquals(highSurrogate, result.highSurrogate());
        assertEquals(lowSurrogate, result.lowSurrogate());
    }

    @Test
    void testDecomposeStringBasic() {
        List<UnicodeQueryResult> results = service.decomposeString("AB");
        
        assertEquals(2, results.size());
        assertEquals(65, results.get(0).codepoint());
        assertEquals(66, results.get(1).codepoint());
        assertEquals("LATIN CAPITAL LETTER A", results.get(0).name());
        assertEquals("LATIN CAPITAL LETTER B", results.get(1).name());
    }

    @Test
    void testDecomposeStringWithEmoji() {
        List<UnicodeQueryResult> results = service.decomposeString("A😊B");
        
        assertEquals(3, results.size());
        assertEquals(65, results.get(0).codepoint());
        assertEquals(0x1F60A, results.get(1).codepoint());
        assertEquals(66, results.get(2).codepoint());
    }

    @Test
    void testSearchByNameCaseInsensitive() {
        List<UnicodeQueryResult> results = service.searchByName("LATIN CAPITAL LETTER A", false, 10);
        
        assertTrue(results.size() >= 1);
        boolean found = results.stream()
                .anyMatch(r -> r.codepoint() == 65 && "LATIN CAPITAL LETTER A".equals(r.name()));
        assertTrue(found);
    }

    @Test
    void testSearchByNameLowerCaseFragment() {
        List<UnicodeQueryResult> results = service.searchByName("latin capital", false, 10);
        
        assertTrue(results.size() >= 1);
        assertTrue(results.get(0).name().toUpperCase().contains("LATIN"));
    }

    @Test
    void testSearchByNameMaxResultsLimit() {
        List<UnicodeQueryResult> results = service.searchByName("ARROW", false, 3);
        
        assertTrue(results.size() <= 3);
    }

    @Test
    void testSearchByNameEmptyResult() {
        List<UnicodeQueryResult> results = service.searchByName("ZZZ_NONEXISTENT_XXX", false, 10);
        
        assertTrue(results.isEmpty());
    }

    @Test
    void testExecuteQueryCodepointType() {
        UnicodeQueryRequest request = new UnicodeQueryRequest(
                UnicodeQueryRequest.QueryType.CODEPOINT,
                null, 65, null, null, null, false, 10
        );
        
        Object result = service.executeQuery(request);
        assertTrue(result instanceof UnicodeQueryResult);
        assertEquals(65, ((UnicodeQueryResult) result).codepoint());
    }

    @Test
    void testExecuteQueryCharacterType() {
        UnicodeQueryRequest request = new UnicodeQueryRequest(
                UnicodeQueryRequest.QueryType.CHARACTER,
                "B", null, null, null, null, false, 10
        );
        
        Object result = service.executeQuery(request);
        assertTrue(result instanceof UnicodeQueryResult);
        assertEquals(66, ((UnicodeQueryResult) result).codepoint());
    }

    @Test
    void testExecuteQueryNameSearchType() {
        UnicodeQueryRequest request = new UnicodeQueryRequest(
                UnicodeQueryRequest.QueryType.NAME_SEARCH,
                null, null, null, null, "LATIN CAPITAL LETTER A", false, 5
        );
        
        Object result = service.executeQuery(request);
        assertTrue(result instanceof List);
        assertFalse(((List<?>) result).isEmpty());
    }

    @Test
    void testUtf16RepresentationForBmp() {
        UnicodeQueryResult result = service.queryByCodepoint(65);
        assertEquals("U+0041", result.utf16Representation());
    }

    @Test
    void testUtf16RepresentationForSupplementary() {
        UnicodeQueryResult result = service.queryBySurrogatePair(0xD83D, 0xDE0A);
        assertTrue(result.utf16Representation().contains("U+D83D"));
        assertTrue(result.utf16Representation().contains("U+DE0A"));
    }

    @Test
    void testCategoryCodeAndNameMatch() {
        UnicodeQueryResult result = service.queryByCodepoint(65);
        String categoryCode = result.categoryCode();
        String categoryName = result.category();
        
        assertNotNull(categoryCode);
        assertNotNull(categoryName);
        assertFalse(categoryCode.isEmpty());
        assertFalse(categoryName.isEmpty());
    }
}
