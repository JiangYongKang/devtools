package com.devtools.semver.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.semver.SemVerCompareRequest;
import com.devtools.semver.SemVerCompareResult;
import com.devtools.semver.SemVerService;

import java.util.List;

class SemVerServiceSuccessTest {

    private SemVerService service;

    @BeforeEach
    void setUp() {
        service = new SemVerService();
    }

    @Test
    void testCompareSimpleVersions() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0", "2.0.0", null, null, null, null
        );
        SemVerCompareResult result = service.compare(request);

        assertTrue(result.comparison() < 0);
        assertFalse(result.equal());
        assertFalse(result.compatible());
    }

    @Test
    void testCompareEqualVersions() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.2.3", "1.2.3", null, null, null, null
        );
        SemVerCompareResult result = service.compare(request);

        assertEquals(0, result.comparison());
        assertTrue(result.equal());
        assertTrue(result.compatible());
    }

    @Test
    void testCompareReleaseVsPreRelease() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0-alpha", "1.0.0", null, null, null, null
        );
        SemVerCompareResult result = service.compare(request);

        assertTrue(result.comparison() < 0);
        assertFalse(result.equal());
    }

    @Test
    void testComparePreReleaseOrder() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0-alpha", "1.0.0-beta", null, null, null, null
        );
        SemVerCompareResult result = service.compare(request);

        assertTrue(result.comparison() < 0);
    }

    @Test
    void testCompareBuildMetadataIgnored() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0+build.123", "1.0.0+build.456", null, null, null, null
        );
        SemVerCompareResult result = service.compare(request);

        assertEquals(0, result.comparison());
        assertTrue(result.equal());
    }

    @Test
    void testCompatibleSameMajor() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.5.0", "1.2.0", null, null, null, null
        );
        SemVerCompareResult result = service.compare(request);

        assertTrue(result.compatible());
    }

    @Test
    void testCompatibleDifferentMajor() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "2.0.0", "1.2.0", null, null, null, null
        );
        SemVerCompareResult result = service.compare(request);

        assertFalse(result.compatible());
    }

    @Test
    void testSortSimpleVersions() {
        List<String> versions = List.of("2.0.0", "1.0.0", "1.5.0");
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, null
        );
        SemVerCompareResult result = service.sort(request);

        List<String> sorted = result.sortedVersions();
        assertEquals(3, sorted.size());
        assertEquals("1.0.0", sorted.get(0));
        assertEquals("1.5.0", sorted.get(1));
        assertEquals("2.0.0", sorted.get(2));
    }

    @Test
    void testSortPreReleaseOrdering() {
        List<String> versions = List.of("1.0.0-beta", "1.0.0", "1.0.0-alpha");
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, null
        );
        SemVerCompareResult result = service.sort(request);

        List<String> sorted = result.sortedVersions();
        assertEquals("1.0.0-alpha", sorted.get(0));
        assertEquals("1.0.0-beta", sorted.get(1));
        assertEquals("1.0.0", sorted.get(2));
    }

    @Test
    void testSortDescending() {
        List<String> versions = List.of("1.0.0", "2.0.0", "1.5.0");
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, false
        );
        SemVerCompareResult result = service.sort(request);

        List<String> sorted = result.sortedVersions();
        assertEquals("2.0.0", sorted.get(0));
        assertEquals("1.5.0", sorted.get(1));
        assertEquals("1.0.0", sorted.get(2));
    }

    @Test
    void testSortWithBuildMetadata() {
        List<String> versions = List.of("1.0.0+build2", "1.0.0+build1");
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, true, null
        );
        SemVerCompareResult result = service.sort(request);

        List<String> sorted = result.sortedVersions();
        assertEquals("1.0.0+build1", sorted.get(0));
        assertEquals("1.0.0+build2", sorted.get(1));
    }

    @Test
    void testSortEmptyList() {
        List<String> versions = List.of();
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, null
        );
        SemVerCompareResult result = service.sort(request);

        assertTrue(result.sortedVersions().isEmpty());
        assertEquals(0, result.validCount());
        assertEquals(0, result.invalidCount());
    }

    @Test
    void testSortWithInvalidVersions() {
        List<String> versions = List.of("1.0.0", "invalid", "2.0.0");
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, null
        );
        SemVerCompareResult result = service.sort(request);

        assertEquals(2, result.validCount());
        assertEquals(1, result.invalidCount());
        assertEquals(2, result.sortedVersions().size());
        assertEquals(1, result.invalidVersions().size());
    }

    @Test
    void testComparePreReleaseNumeric() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0-alpha.2", "1.0.0-alpha.10", null, null, null, null
        );
        SemVerCompareResult result = service.compare(request);

        assertTrue(result.comparison() < 0);
    }
}
