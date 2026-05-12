package com.devtools.pathnorm.test;

import com.devtools.pathnorm.PathNormException;
import com.devtools.pathnorm.PathNormPlatform;
import com.devtools.pathnorm.PathNormRequest;
import com.devtools.pathnorm.PathNormResult;
import com.devtools.pathnorm.PathNormService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PathNormServiceTest {

    private final PathNormService service = new PathNormService();

    @Test
    void testNormalizeWindowsDriveCaseNormalization() {
        PathNormRequest request = new PathNormRequest("c:\\users\\test", PathNormPlatform.WINDOWS, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("c:\\users\\test", result.originalPath());
        assertEquals("C:\\users\\test", result.normalizedPath());
        assertEquals(PathNormPlatform.WINDOWS, result.platform());
        assertFalse(result.hasReservedName());
        assertFalse(result.hasEmptySegment());
        assertFalse(result.isRootEscape());
    }

    @Test
    void testNormalizeWindowsDriveCasePreserved() {
        PathNormRequest request = new PathNormRequest("c:\\users\\test", PathNormPlatform.WINDOWS, true, true, false);
        PathNormResult result = service.normalize(request);
        assertEquals("c:\\users\\test", result.normalizedPath());
    }

    @Test
    void testNormalizeWindowsDoubleSeparatorFold() {
        PathNormRequest request = new PathNormRequest("C:\\\\users\\\\\\\\test", PathNormPlatform.WINDOWS, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("C:\\users\\test", result.normalizedPath());
        assertTrue(result.hasEmptySegment());
    }

    @Test
    void testNormalizeWindowsParentReferenceResolution() {
        PathNormRequest request = new PathNormRequest("C:\\users\\..\\test\\.\\file.txt", PathNormPlatform.WINDOWS, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("C:\\test\\file.txt", result.normalizedPath());
    }

    @Test
    void testNormalizeWindowsParentReferenceNotResolved() {
        PathNormRequest request = new PathNormRequest("C:\\users\\..\\test", PathNormPlatform.WINDOWS, false, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("C:\\users\\..\\test", result.normalizedPath());
    }

    @Test
    void testNormalizeWindowsReservedName() {
        PathNormRequest request = new PathNormRequest("C:\\temp\\nul.txt", PathNormPlatform.WINDOWS, true, false, true);
        PathNormResult result = service.normalize(request);
        assertTrue(result.hasReservedName());
        assertFalse(result.warnings().isEmpty());
        assertTrue(result.warnings().get(0).contains("nul"));
    }

    @Test
    void testNormalizeWindowsUncPath() {
        PathNormRequest request = new PathNormRequest("\\\\server\\share\\file.txt", PathNormPlatform.WINDOWS, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("\\\\server\\share\\file.txt", result.normalizedPath());
    }

    @Test
    void testNormalizeWindowsRootEscape() {
        PathNormRequest request = new PathNormRequest("C:\\..\\..\\outside", PathNormPlatform.WINDOWS, true, false, false);
        PathNormResult result = service.normalize(request);
        assertTrue(result.isRootEscape());
        assertTrue(result.warnings().stream().anyMatch(w -> w.contains("traversal")));
    }

    @Test
    void testNormalizePosixAbsolutePath() {
        PathNormRequest request = new PathNormRequest("/home/user/docs", PathNormPlatform.POSIX, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("/home/user/docs", result.normalizedPath());
        assertEquals(PathNormPlatform.POSIX, result.platform());
    }

    @Test
    void testNormalizePosixDoubleSeparator() {
        PathNormRequest request = new PathNormRequest("/home//user//docs//", PathNormPlatform.POSIX, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("/home/user/docs", result.normalizedPath());
        assertTrue(result.hasEmptySegment());
    }

    @Test
    void testNormalizePosixParentReference() {
        PathNormRequest request = new PathNormRequest("/home/user/../docs/./file.txt", PathNormPlatform.POSIX, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("/home/docs/file.txt", result.normalizedPath());
    }

    @Test
    void testNormalizePosixRelativePath() {
        PathNormRequest request = new PathNormRequest("docs/../test/./file.txt", PathNormPlatform.POSIX, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("test/file.txt", result.normalizedPath());
    }

    @Test
    void testNormalizePosixRootEscape() {
        PathNormRequest request = new PathNormRequest("/../../outside", PathNormPlatform.POSIX, true, false, false);
        PathNormResult result = service.normalize(request);
        assertTrue(result.isRootEscape());
    }

    @Test
    void testNormalizeNeutralMixedSeparators() {
        PathNormRequest request = new PathNormRequest("docs\\test/file.txt", PathNormPlatform.NEUTRAL, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("docs/test/file.txt", result.normalizedPath());
        assertEquals(PathNormPlatform.NEUTRAL, result.platform());
    }

    @Test
    void testNormalizeNeutralDoubleMixedSeparators() {
        PathNormRequest request = new PathNormRequest("docs\\\\test//file.txt", PathNormPlatform.NEUTRAL, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("docs/test/file.txt", result.normalizedPath());
        assertTrue(result.hasEmptySegment());
    }

    @Test
    void testNormalizeEmptyPath() {
        PathNormRequest request = new PathNormRequest("");
        PathNormException exception = assertThrows(PathNormException.class, () -> service.normalize(request));
        assertEquals("EMPTY_PATH", exception.getErrorCode());
    }

    @Test
    void testNormalizeNullPath() {
        PathNormRequest request = new PathNormRequest(null);
        PathNormException exception = assertThrows(PathNormException.class, () -> service.normalize(request));
        assertEquals("NULL_PATH", exception.getErrorCode());
    }

    @Test
    void testNormalizeNullRequest() {
        PathNormException exception = assertThrows(PathNormException.class, () -> service.normalize(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNormalizePathTooLong() {
        String longPath = "a".repeat(5000);
        PathNormRequest request = new PathNormRequest(longPath);
        PathNormException exception = assertThrows(PathNormException.class, () -> service.normalize(request));
        assertEquals("PATH_TOO_LONG", exception.getErrorCode());
    }

    @Test
    void testNormalizeDepthTooLarge() {
        String deepPath = "/" + "dir/".repeat(300);
        PathNormRequest request = new PathNormRequest(deepPath, PathNormPlatform.POSIX, true, false, false);
        PathNormException exception = assertThrows(PathNormException.class, () -> service.normalize(request));
        assertEquals("DEPTH_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testNormalizeCurrentDirectoryPosix() {
        PathNormRequest request = new PathNormRequest(".", PathNormPlatform.POSIX, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals(".", result.normalizedPath());
    }

    @Test
    void testNormalizeRootPosix() {
        PathNormRequest request = new PathNormRequest("/", PathNormPlatform.POSIX, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("/", result.normalizedPath());
    }

    @Test
    void testNormalizeRootWindows() {
        PathNormRequest request = new PathNormRequest("C:\\", PathNormPlatform.WINDOWS, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("C:\\", result.normalizedPath());
    }

    @Test
    void testNormalizeParentOnlyPosix() {
        PathNormRequest request = new PathNormRequest("..", PathNormPlatform.POSIX, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("..", result.normalizedPath());
    }

    @Test
    void testNormalizeMultipleParentsRelative() {
        PathNormRequest request = new PathNormRequest("../../dir/../file", PathNormPlatform.POSIX, true, false, false);
        PathNormResult result = service.normalize(request);
        assertEquals("../../file", result.normalizedPath());
    }
}
