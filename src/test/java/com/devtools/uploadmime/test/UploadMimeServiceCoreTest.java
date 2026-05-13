package com.devtools.uploadmime.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.uploadmime.UploadMimeException;
import com.devtools.uploadmime.UploadMimeRequest;
import com.devtools.uploadmime.UploadMimeResult;
import com.devtools.uploadmime.UploadMimeService;

class UploadMimeServiceCoreTest {

    private UploadMimeService service;

    @BeforeEach
    void setUp() {
        service = new UploadMimeService();
    }

    @Test
    void testSuccess_AgreedType() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        UploadMimeRequest request = new UploadMimeRequest(
                "test.png",
                "image/png",
                1024L,
                pngHeader,
                null
        );

        UploadMimeResult result = service.check(request);

        assertNotNull(result);
        assertTrue(result.allowed());
        assertEquals("image/png", result.detectedMimeType());
        assertEquals("image/png", result.declaredMimeType());
        assertEquals(UploadMimeResult.ConflictStatus.AGREED, result.conflictStatus());
    }

    @Test
    void testSuccess_MagicOnly() {
        byte[] jpegHeader = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        UploadMimeRequest request = new UploadMimeRequest(
                "photo.jpg",
                null,
                2048L,
                jpegHeader,
                null
        );

        UploadMimeResult result = service.check(request);

        assertTrue(result.allowed());
        assertEquals("image/jpeg", result.detectedMimeType());
        assertNull(result.declaredMimeType());
        assertEquals(UploadMimeResult.ConflictStatus.MAGIC_ONLY, result.conflictStatus());
    }

    @Test
    void testError_TypeConflict() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        UploadMimeRequest request = new UploadMimeRequest(
                "malicious.png",
                "application/pdf",
                1024L,
                pngHeader,
                null
        );

        UploadMimeException ex = assertThrows(UploadMimeException.class, () -> service.check(request));
        assertEquals("TYPE_CONFLICT", ex.getErrorCode());
        assertTrue(ex.getMessage().contains("conflicts"));
        assertNotNull(ex.getErrorDetail());
    }

    @Test
    void testError_ExtensionNotAllowed() {
        byte[] exeHeader = new byte[]{0x4D, 0x5A, (byte) 0x90, 0x00};
        UploadMimeRequest request = new UploadMimeRequest(
                "program.exe",
                "application/octet-stream",
                4096L,
                exeHeader,
                null
        );

        UploadMimeException ex = assertThrows(UploadMimeException.class, () -> service.check(request));
        assertEquals("EXTENSION_NOT_ALLOWED", ex.getErrorCode());
    }

    @Test
    void testError_ContentTooLarge() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        UploadMimeRequest request = new UploadMimeRequest(
                "large.png",
                "image/png",
                200 * 1024 * 1024L,
                pngHeader,
                null
        );

        UploadMimeException ex = assertThrows(UploadMimeException.class, () -> service.check(request));
        assertEquals("CONTENT_TOO_LARGE", ex.getErrorCode());
        assertTrue(ex.getErrorDetail().contains("Maximum"));
    }

    @Test
    void testError_TooManyChunks() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        UploadMimeRequest request = new UploadMimeRequest(
                "chunked.png",
                "image/png",
                1024L,
                pngHeader,
                Collections.nCopies(100, new UploadMimeRequest.ChunkSummary(0, 10L, "digest"))
        );

        UploadMimeException ex = assertThrows(UploadMimeException.class, () -> service.check(request));
        assertEquals("TOO_MANY_CHUNKS", ex.getErrorCode());
    }

    @Test
    void testError_InvalidHeaderTooShort() {
        byte[] shortHeader = new byte[]{0x01, 0x02, 0x03};
        UploadMimeRequest request = new UploadMimeRequest(
                "test.png",
                "image/png",
                1024L,
                shortHeader,
                null
        );

        UploadMimeException ex = assertThrows(UploadMimeException.class, () -> service.check(request));
        assertEquals("INVALID_HEADER", ex.getErrorCode());
    }

    @Test
    void testError_NullFilename() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        UploadMimeRequest request = new UploadMimeRequest(
                null,
                "image/png",
                1024L,
                pngHeader,
                null
        );

        UploadMimeException ex = assertThrows(UploadMimeException.class, () -> service.check(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testError_DetectedMimeNotAllowed() {
        byte[] unknownHeader = new byte[]{0x00, 0x01, 0x02, 0x03};
        UploadMimeRequest request = new UploadMimeRequest(
                "test.png",
                "image/png",
                1024L,
                unknownHeader,
                null
        );

        UploadMimeException ex = assertThrows(UploadMimeException.class, () -> service.check(request));
        assertEquals("DECLARED_NOT_TRUSTED", ex.getErrorCode());
    }

    @Test
    void testOutputDeterminism() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        UploadMimeRequest request = new UploadMimeRequest(
                "test.PNG",
                "IMAGE/PNG; charset=utf-8",
                1024L,
                pngHeader,
                null
        );

        UploadMimeResult result1 = service.check(request);
        UploadMimeResult result2 = service.check(request);

        assertEquals(result1.allowed(), result2.allowed());
        assertEquals(result1.policyVersion(), result2.policyVersion());
        assertEquals(result1.detectedMimeType(), result2.detectedMimeType());
        assertEquals(result1.declaredMimeType(), result2.declaredMimeType());
        assertEquals(result1.conflictStatus(), result2.conflictStatus());
    }

    @Test
    void testGzipDetection() {
        byte[] gzipHeader = new byte[]{0x1F, (byte) 0x8B, 0x08, 0x00};
        UploadMimeRequest request = new UploadMimeRequest(
                "archive.gz",
                "application/gzip",
                512L,
                gzipHeader,
                null
        );

        UploadMimeResult result = service.check(request);

        assertTrue(result.allowed());
        assertEquals("application/gzip", result.detectedMimeType());
        assertEquals(UploadMimeResult.ConflictStatus.AGREED, result.conflictStatus());
    }

    @Test
    void testPdfDetection() {
        byte[] pdfHeader = new byte[]{0x25, 0x50, 0x44, 0x46};
        UploadMimeRequest request = new UploadMimeRequest(
                "document.pdf",
                "application/pdf",
                8192L,
                pdfHeader,
                null
        );

        UploadMimeResult result = service.check(request);

        assertTrue(result.allowed());
        assertEquals("application/pdf", result.detectedMimeType());
    }

    @Test
    void testZipContainerDetection() {
        byte[] zipHeader = new byte[]{0x50, 0x4B, 0x03, 0x04};
        UploadMimeRequest request = new UploadMimeRequest(
                "package.zip",
                "application/zip",
                4096L,
                zipHeader,
                null
        );

        UploadMimeResult result = service.check(request);

        assertTrue(result.allowed());
        assertEquals("application/zip", result.detectedMimeType());
    }
}
