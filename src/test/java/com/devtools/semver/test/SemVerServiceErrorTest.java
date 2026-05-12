package com.devtools.semver.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.semver.SemVerCompareRequest;
import com.devtools.semver.SemVerException;
import com.devtools.semver.SemVerService;

import java.util.ArrayList;
import java.util.List;

class SemVerServiceErrorTest {

    private SemVerService service;

    @BeforeEach
    void setUp() {
        service = new SemVerService();
    }

    @Test
    void testCompareNullInput() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testCompareInvalidVersionFormat() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "invalid", "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("INVALID_CORE_VERSION", ex.getErrorCode());
    }

    @Test
    void testCompareLeadingZero() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.01.0", "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("INVALID_CORE_VERSION", ex.getErrorCode());
    }

    @Test
    void testCompareEmptyPreRelease() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0-", "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("INVALID_PRERELEASE", ex.getErrorCode());
    }

    @Test
    void testCompareEmptyBuildMetadata() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0+", "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("INVALID_BUILD_METADATA", ex.getErrorCode());
    }

    @Test
    void testCompareVersionTooLong() {
        String longVersion = "1.0.0-" + "a".repeat(300);
        SemVerCompareRequest request = new SemVerCompareRequest(
                longVersion, "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("VERSION_TOO_LONG", ex.getErrorCode());
    }

    @Test
    void testSortNullVersions() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.sort(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testSortTooManyVersions() {
        List<String> versions = new ArrayList<>();
        for (int i = 0; i <= SemVerService.getDefaultMaxVersionCount(); i++) {
            versions.add("1.0.0");
        }

        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.sort(request));
        assertEquals("TOO_MANY_VERSIONS", ex.getErrorCode());
    }

    @Test
    void testSortBatchProductExceeded() {
        List<String> versions = new ArrayList<>();
        String longVersion = "1.0.0-" + "a".repeat(2000);
        for (int i = 0; i < 60; i++) {
            versions.add(longVersion);
        }

        SemVerCompareRequest request = new SemVerCompareRequest(
                null, null, null, versions, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.sort(request));
        assertEquals("BATCH_PRODUCT_EXCEEDED", ex.getErrorCode());
    }

    @Test
    void testInvalidMaxLengthParameter() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0", "2.0.0", 3, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("INVALID_PARAMETER", ex.getErrorCode());
    }

    @Test
    void testPreReleaseNumericLeadingZero() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0-alpha.01", "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("INVALID_PRERELEASE", ex.getErrorCode());
    }

    @Test
    void testInvalidCharactersInPreRelease() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0-alpha@beta", "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("INVALID_PRERELEASE", ex.getErrorCode());
    }

    @Test
    void testEmptyVersionString() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "", "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("EMPTY_VERSION", ex.getErrorCode());
    }

    @Test
    void testCoreVersionTooFewSegments() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0", "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("INVALID_CORE_VERSION", ex.getErrorCode());
    }

    @Test
    void testCoreVersionTooManySegments() {
        SemVerCompareRequest request = new SemVerCompareRequest(
                "1.0.0.0", "1.0.0", null, null, null, null
        );

        SemVerException ex = assertThrows(SemVerException.class, () -> service.compare(request));
        assertEquals("INVALID_CORE_VERSION", ex.getErrorCode());
    }
}
