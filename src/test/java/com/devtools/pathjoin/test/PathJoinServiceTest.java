package com.devtools.pathjoin.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.devtools.pathjoin.EncodingPolicy;
import com.devtools.pathjoin.PathJoinException;
import com.devtools.pathjoin.PathJoinRequest;
import com.devtools.pathjoin.PathJoinResult;
import com.devtools.pathjoin.PathJoinService;
import com.devtools.pathjoin.PathMode;

class PathJoinServiceTest {

    private final PathJoinService service = new PathJoinService();

    @Test
    void testBasicUrlJoin() {
        List<String> segments = List.of("https://example.com", "api", "v1", "users");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, null, null, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("https://example.com/api/v1/users", result.result());
        assertEquals(PathMode.URL, result.mode());
        assertEquals(4, result.segmentCount());
    }

    @Test
    void testUrlWithTrailingSlashSegments() {
        List<String> segments = List.of("https://example.com/", "/api/", "v1/");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, null, true, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("https://example.com/api/v1/", result.result());
        assertTrue(result.hadTrailingSlash());
    }

    @Test
    void testUrlAbsoluteOverride() {
        List<String> segments = List.of(
                "https://old.com/base",
                "relative",
                "https://new.com/newbase",
                "path"
        );
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                true, null, null, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("https://new.com/newbase/path", result.result());
        assertTrue(result.hadAbsoluteOverride());
    }

    @Test
    void testUrlNoAbsoluteOverride() {
        List<String> segments = List.of(
                "https://base.com/",
                "https://override.com/",
                "path"
        );
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                false, null, null, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertFalse(result.hadAbsoluteOverride());
    }

    @Test
    void testDotSegmentNormalization() {
        List<String> segments = List.of("/base", "./a", "b/../c", "d");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.FILE_POSIX,
                null, false, null, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("/base/a/c/d", result.result());
    }

    @Test
    void testRejectDotDotThrowsException() {
        List<String> segments = List.of("/base", "..", "etc");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, true, null, null, null, null
        );

        PathJoinException exception = assertThrows(PathJoinException.class, () -> service.join(request));
        assertEquals("PATH_TRAVERSAL", exception.getErrorCode());
        assertEquals(1, exception.getSegmentIndex());
    }

    @Test
    void testInvalidSchemeThrowsException() {
        List<String> segments = List.of("javascript:alert('xss')", "test");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, null, null, null, null, null
        );

        PathJoinException exception = assertThrows(PathJoinException.class, () -> service.join(request));
        assertEquals("INVALID_SCHEME", exception.getErrorCode());
    }

    @Test
    void testPosixFilePathJoin() {
        List<String> segments = List.of("/home", "user", "documents");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.FILE_POSIX,
                null, null, null, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("/home/user/documents", result.result());
    }

    @Test
    void testWindowsFilePathJoin() {
        List<String> segments = List.of("C:", "Users", "Public");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.FILE_WINDOWS,
                null, null, null, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("C:\\Users\\Public", result.result());
    }

    @Test
    void testWindowsAbsoluteDrivePath() {
        List<String> segments = List.of("C:\\", "Program Files", "App");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.FILE_WINDOWS,
                null, null, null, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("C:\\Program Files\\App", result.result());
    }

    @Test
    void testTooManySegmentsThrowsException() {
        List<String> segments = java.util.stream.Stream.generate(() -> "a")
                .limit(51)
                .toList();
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, null, null, null, null, null
        );

        PathJoinException exception = assertThrows(PathJoinException.class, () -> service.join(request));
        assertEquals("TOO_MANY_SEGMENTS", exception.getErrorCode());
    }

    @Test
    void testCustomMaxSegments() {
        List<String> segments = List.of("a", "b", "c");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, null, null, null, 2, null
        );

        PathJoinException exception = assertThrows(PathJoinException.class, () -> service.join(request));
        assertEquals("TOO_MANY_SEGMENTS", exception.getErrorCode());
    }

    @Test
    void testResultTooLongThrowsException() {
        String longSegment = "a".repeat(1000);
        List<String> segments = List.of(longSegment, longSegment);
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, null, null, null, null, 500
        );

        PathJoinException exception = assertThrows(PathJoinException.class, () -> service.join(request));
        assertEquals("RESULT_TOO_LONG", exception.getErrorCode());
    }

    @Test
    void testNullSegmentsListThrowsException() {
        PathJoinRequest request = new PathJoinRequest(null);
        PathJoinException exception = assertThrows(PathJoinException.class, () -> service.join(request));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testEmptySegmentsList() {
        List<String> segments = List.of();
        PathJoinRequest request = new PathJoinRequest(segments);
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("", result.result());
        assertEquals(0, result.segmentCount());
    }

    @Test
    void testPercentEncodingNormalizeToUppercase() {
        List<String> segments = List.of("https://example.com/%2f%3a", "path");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, null, null, EncodingPolicy.NORMALIZE_TO_UPPERCASE, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertTrue(result.result().contains("%2F"));
        assertTrue(result.result().contains("%3A"));
    }

    @Test
    void testEncodingPreserve() {
        List<String> segments = List.of("https://example.com/%2f%3a", "path");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, null, null, EncodingPolicy.PRESERVE, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertTrue(result.result().contains("%2f"));
        assertTrue(result.result().contains("%3a"));
    }

    @Test
    void testDoubleSlashFolding() {
        List<String> segments = List.of("https://example.com", "a//b", "c///d");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, null, null, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("https://example.com/a/b/c/d", result.result());
    }

    @Test
    void testDeterministicOutput() {
        List<String> segments = List.of("https://example.com", "api", "v1", "resource");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                true, true, false, EncodingPolicy.PRESERVE, null, null
        );

        PathJoinResult r1 = service.join(request);
        PathJoinResult r2 = service.join(request);

        assertEquals(r1.result(), r2.result());
        assertEquals(r1.segmentCount(), r2.segmentCount());
        assertEquals(r1.hadAbsoluteOverride(), r2.hadAbsoluteOverride());
    }

    @Test
    void testWindowsMixedSeparators() {
        List<String> segments = List.of("C:\\base", "mid/path", "end");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.FILE_WINDOWS,
                null, null, null, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("C:\\base\\mid\\path\\end", result.result());
    }

    @Test
    void testProtocolRelativeUrl() {
        List<String> segments = List.of("//example.com", "path");
        PathJoinRequest request = new PathJoinRequest(
                segments,
                PathMode.URL,
                null, null, null, null, null, null
        );
        PathJoinResult result = service.join(request);

        assertNotNull(result);
        assertEquals("//example.com/path", result.result());
    }
}
