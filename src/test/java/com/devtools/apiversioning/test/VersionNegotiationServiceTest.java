package com.devtools.apiversioning.test;

import com.devtools.apiversioning.ApiVersioningException;
import com.devtools.apiversioning.NegotiationResponse;
import com.devtools.apiversioning.VersionNegotiationService;
import com.devtools.apiversioning.VersionStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VersionNegotiationServiceTest {

    private final VersionNegotiationService service = new VersionNegotiationService();

    @Test
    void testDefaultVersionNegotiation() {
        NegotiationResponse response = service.negotiate(null, null);
        assertNotNull(response);
        assertNull(response.requestedVersion());
        assertNotNull(response.effectiveVersion());
        assertNotNull(response.matrix());
        assertNotNull(response.matrix().defaultVersion());
        assertEquals(response.effectiveVersion(), response.matrix().defaultVersion());
    }

    @Test
    void testExplicitActiveVersion() {
        NegotiationResponse response = service.negotiate("2.2", null);
        assertNotNull(response);
        assertEquals("2.2", response.requestedVersion());
        assertEquals("2.2", response.effectiveVersion());
        assertEquals("active", response.status());
        assertEquals(VersionStatus.ACTIVE.getCode(), response.statusCode());
    }

    @Test
    void testExplicitActiveVersionViaQueryParam() {
        NegotiationResponse response = service.negotiate(null, "2.1");
        assertNotNull(response);
        assertEquals("2.1", response.requestedVersion());
        assertEquals("2.1", response.effectiveVersion());
    }

    @Test
    void testDeprecationWarning() {
        NegotiationResponse response = service.negotiate("1.1", null);
        assertNotNull(response);
        assertEquals("deprecated-warning", response.statusCode());
        assertNotNull(response.deprecation());
        assertNotNull(response.warnings());
        assertFalse(response.warnings().isEmpty());
    }

    @Test
    void testVersionRejected() {
        ApiVersioningException ex = assertThrows(ApiVersioningException.class,
                () -> service.negotiate("1.0", null));
        assertEquals(ApiVersioningException.ErrorCode.VERSION_REJECTED, ex.getErrorCode());
    }

    @Test
    void testInvalidVersionFormat() {
        ApiVersioningException ex = assertThrows(ApiVersioningException.class,
                () -> service.negotiate("invalid-version", null));
        assertEquals(ApiVersioningException.ErrorCode.INVALID_VERSION_FORMAT, ex.getErrorCode());
    }

    @Test
    void testMutuallyExclusiveParams() {
        ApiVersioningException ex = assertThrows(ApiVersioningException.class,
                () -> service.negotiate("2.0", "2.0"));
        assertEquals(ApiVersioningException.ErrorCode.MUTUALLY_EXCLUSIVE_PARAMS, ex.getErrorCode());
    }

    @Test
    void testHeaderTooLarge() {
        String largeVersion = "a".repeat(2000);
        ApiVersioningException ex = assertThrows(ApiVersioningException.class,
                () -> service.negotiate(largeVersion, null));
        assertEquals(ApiVersioningException.ErrorCode.HEADER_TOO_LARGE, ex.getErrorCode());
    }

    @Test
    void testPreviewChannel() {
        NegotiationResponse response = service.negotiate("3.0-beta", null);
        assertNotNull(response);
        assertEquals("3.0-beta", response.requestedVersion());
        assertEquals("3.0-beta", response.effectiveVersion());
    }

    @Test
    void testVersionNotSupported() {
        ApiVersioningException ex = assertThrows(ApiVersioningException.class,
                () -> service.negotiate("99.99", null));
        assertEquals(ApiVersioningException.ErrorCode.VERSION_NOT_SUPPORTED, ex.getErrorCode());
    }

    @Test
    void testBestMatchSameMajor() {
        NegotiationResponse response = service.negotiate("2.99", null);
        assertNotNull(response);
        assertEquals("2.99", response.requestedVersion());
        assertTrue(response.effectiveVersion().startsWith("2."));
    }

    @Test
    void testMatrixContainsVersions() {
        NegotiationResponse response = service.negotiate(null, null);
        assertNotNull(response.matrix());
        assertNotNull(response.matrix().activeVersions());
        assertNotNull(response.matrix().deprecatedVersions());
        assertNotNull(response.matrix().rejectedVersions());
        assertFalse(response.matrix().activeVersions().isEmpty());
    }

    @Test
    void testDeprecationCalendarInfo() {
        NegotiationResponse response = service.negotiate("2.0", null);
        assertNotNull(response.deprecation());
        assertTrue(response.deprecation().hasMigrationGuideUrl() || response.deprecation().hasSunsetPolicyUrl());
    }

    @Test
    void testApiVersioningExceptionTwoArgConstructor() {
        ApiVersioningException ex = new ApiVersioningException(
                ApiVersioningException.ErrorCode.INVALID_VERSION_FORMAT,
                "Test message"
        );
        assertEquals(ApiVersioningException.ErrorCode.INVALID_VERSION_FORMAT, ex.getErrorCode());
        assertEquals("Test message", ex.getMessage());
        assertNull(ex.getDetail());
        assertFalse(ex.hasDetail());
    }

    @Test
    void testApiVersioningExceptionThreeArgConstructor() {
        ApiVersioningException ex = new ApiVersioningException(
                ApiVersioningException.ErrorCode.VERSION_NOT_SUPPORTED,
                "Test error",
                "Test detail"
        );
        assertEquals(ApiVersioningException.ErrorCode.VERSION_NOT_SUPPORTED, ex.getErrorCode());
        assertEquals("Test error", ex.getMessage());
        assertEquals("Test detail", ex.getDetail());
        assertTrue(ex.hasDetail());
    }

    @Test
    void testApiVersioningExceptionWithBlankDetail() {
        ApiVersioningException ex = new ApiVersioningException(
                ApiVersioningException.ErrorCode.HEADER_TOO_LARGE,
                "Test error",
                "   "
        );
        assertEquals(ApiVersioningException.ErrorCode.HEADER_TOO_LARGE, ex.getErrorCode());
        assertFalse(ex.hasDetail());
    }
}
