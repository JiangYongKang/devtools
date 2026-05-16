package com.devtools.depcmatrix.test;

import com.devtools.depcmatrix.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class DepcMatrixCoreTest {

    private DepcMatrixService service;

    @BeforeEach
    void setUp() {
        service = new DepcMatrixService();
    }

    @Test
    void testSemVerParsing() {
        SemanticVersion v1 = new SemanticVersion("1.0.0");
        SemanticVersion v2 = new SemanticVersion("1.1.0");
        SemanticVersion v3 = new SemanticVersion("2.0.0-alpha");

        assertTrue(v1.compareTo(v2) < 0);
        assertTrue(v2.compareTo(v3) < 0);
        assertEquals(1, v1.getMajor());
        assertEquals(0, v1.getMinor());
        assertEquals(0, v1.getPatch());
    }

    @Test
    void testInvalidSemVer() {
        assertThrows(DepcMatrixException.class, () -> new SemanticVersion("invalid"));
        assertThrows(DepcMatrixException.class, () -> new SemanticVersion("1.0"));
        assertThrows(DepcMatrixException.class, () -> new SemanticVersion(""));
    }

    @Test
    void testVersionRangeContains() {
        VersionRange range1 = new VersionRange("[1.0.0, 2.0.0]");
        assertTrue(range1.contains("1.0.0"));
        assertTrue(range1.contains("1.5.0"));
        assertTrue(range1.contains("2.0.0"));
        assertFalse(range1.contains("0.9.0"));
        assertFalse(range1.contains("2.0.1"));
    }

    @Test
    void testVersionRangeExclusive() {
        VersionRange range = new VersionRange("(1.0.0, 2.0.0)");
        assertFalse(range.contains("1.0.0"));
        assertTrue(range.contains("1.0.1"));
        assertTrue(range.contains("1.9.9"));
        assertFalse(range.contains("2.0.0"));
    }

    @Test
    void testRangeOverlaps() {
        VersionRange r1 = new VersionRange("[1.0.0, 2.0.0]");
        VersionRange r2 = new VersionRange("[1.5.0, 2.5.0]");
        VersionRange r3 = new VersionRange("[2.0.1, 3.0.0]");

        assertTrue(r1.overlaps(r2));
        assertFalse(r1.overlaps(r3));
    }

    @Test
    void testRegisterEntry() {
        List<String> ranges = Arrays.asList("[1.0.0, 2.0.0]", "[2.0.1, 3.0.0]");
        MatrixEntry entry = service.registerEntry(
                "spring-core",
                ranges,
                "2024.q1",
                "user1",
                0,
                null,
                null
        );

        assertEquals("spring-core", entry.getComponentId());
        assertEquals(1, entry.getEntryVersion());
        assertEquals(2, entry.getVerifiedRanges().size());
        assertEquals("2024.q1", entry.getEpoch());
    }

    @Test
    void testRegisterNullComponentId() {
        DepcMatrixException e = assertThrows(DepcMatrixException.class, () ->
                service.registerEntry(null, Collections.emptyList(), "epoch", "user", 0, null, null)
        );
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testQueryCompatibilityFound() {
        List<String> ranges = Arrays.asList("[1.0.0, 2.0.0]");
        service.registerEntry("spring-core", ranges, "2024.q1", "user1", 0, null, null);

        DepcMatrixService.QueryResult result = service.queryCompatibility("spring-core", "1.5.0");

        assertTrue(result.isComponentFound());
        assertTrue(result.isVersionVerified());
        assertEquals("1.5.0", result.getVersion());
    }

    @Test
    void testQueryCompatibilityNotFound() {
        DepcMatrixService.QueryResult result = service.queryCompatibility("unknown-lib", "1.0.0");

        assertFalse(result.isComponentFound());
        assertFalse(result.isVersionVerified());
    }

    @Test
    void testQueryVersionNotInRange() {
        List<String> ranges = Arrays.asList("[1.0.0, 2.0.0]");
        service.registerEntry("spring-core", ranges, "2024.q1", "user1", 0, null, null);

        DepcMatrixService.QueryResult result = service.queryCompatibility("spring-core", "3.0.0");

        assertTrue(result.isComponentFound());
        assertFalse(result.isVersionVerified());
    }

    @Test
    void testAddIncompatiblePair() {
        service.addIncompatiblePair(
                "spring-core", "[1.0.0, 2.0.0]",
                "log4j", "[1.2.0, 1.3.0]",
                "Upgrade to log4j 2.x",
                "CVE-2021-44228"
        );

        Set<IncompatiblePair> pairs = service.getIncompatiblePairs();
        assertEquals(1, pairs.size());
    }

    @Test
    void testIncompatiblePairBlocks() {
        List<String> rangesA = Arrays.asList("[1.0.0, 3.0.0]");
        List<String> rangesB = Arrays.asList("[1.0.0, 2.0.0]");
        service.registerEntry("spring-core", rangesA, "2024.q1", "user1", 0, null, null);
        service.registerEntry("log4j", rangesB, "2024.q1", "user1", 0, null, null);

        service.addIncompatiblePair(
                "spring-core", "[1.5.0, 2.5.0]",
                "log4j", "[1.2.0, 1.3.0]",
                "Upgrade to log4j 2.x",
                null
        );

        Map<String, String> versions = new HashMap<>();
        versions.put("spring-core", "2.0.0");
        versions.put("log4j", "1.2.5");

        DepcMatrixService.BatchQueryResult result = service.batchQueryCompatibility(versions);

        assertFalse(result.isAllCompatible());
        assertFalse(result.getIncompatibilityWarnings().isEmpty());
    }

    @Test
    void testMergeEntries() {
        List<String> initialRanges = Arrays.asList("[1.0.0, 2.0.0]");
        service.registerEntry("spring-core", initialRanges, "2024.q1", "user1", 0, null, null);

        List<String> additionalRanges = Arrays.asList("[2.0.1, 3.0.0]");
        DepcMatrixService.MergeResult result = service.mergeEntries(
                "spring-core",
                additionalRanges,
                "user2",
                1
        );

        assertEquals(2, result.getMergedEntry().getEntryVersion());
        assertEquals(2, result.getMergedEntry().getVerifiedRanges().size());
    }

    @Test
    void testMergeVersionConflict() {
        List<String> initialRanges = Arrays.asList("[1.0.0, 2.0.0]");
        service.registerEntry("spring-core", initialRanges, "2024.q1", "user1", 0, null, null);

        DepcMatrixException e = assertThrows(DepcMatrixException.class, () ->
                service.mergeEntries("spring-core", Arrays.asList("[3.0.0, 4.0.0]"), "user", 999)
        );
        assertEquals("VERSION_CONFLICT", e.getErrorCode());
    }

    @Test
    void testMergeOverlapWarning() {
        List<String> initialRanges = Arrays.asList("[1.0.0, 2.0.0]");
        service.registerEntry("spring-core", initialRanges, "2024.q1", "user1", 0, null, null);

        List<String> additionalRanges = Arrays.asList("[1.5.0, 2.5.0]");
        DepcMatrixService.MergeResult result = service.mergeEntries(
                "spring-core",
                additionalRanges,
                "user2",
                1
        );

        assertFalse(result.getOverlapWarnings().isEmpty());
    }

    @Test
    void testExportMatrix() {
        for (int i = 0; i < 5; i++) {
            List<String> ranges = Arrays.asList("[1.0.0, 2.0.0]");
            service.registerEntry("lib-" + i, ranges, "2024.q1", "user", 0, null, null);
        }

        DepcMatrixService.ExportResult result = service.exportMatrix(10, "JSON");

        assertEquals(1, result.getMatrixVersion());
        assertEquals(5, result.getRows().size());
        assertFalse(result.isTruncated());
    }

    @Test
    void testExportTruncated() {
        for (int i = 0; i < 20; i++) {
            List<String> ranges = Arrays.asList("[1.0.0, 2.0.0]");
            service.registerEntry("lib-" + i, ranges, "2024.q1", "user", 0, null, null);
        }

        DepcMatrixService.ExportResult result = service.exportMatrix(5, "JSON");

        assertTrue(result.isTruncated());
        assertEquals(5, result.getRows().size());
    }

    @Test
    void testRangesLimit() {
        List<String> tooManyRanges = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            tooManyRanges.add("[" + i + ".0.0, " + (i+1) + ".0.0]");
        }

        DepcMatrixException e = assertThrows(DepcMatrixException.class, () ->
                service.registerEntry("test-lib", tooManyRanges, "epoch", "user", 0, null, null)
        );
        assertEquals("RANGES_EXCEEDED", e.getErrorCode());
    }
}
