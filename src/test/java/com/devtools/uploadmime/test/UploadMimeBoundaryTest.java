package com.devtools.uploadmime.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.devtools.uploadmime.UploadMimeException;
import com.devtools.uploadmime.UploadMimeMagicRegistry;
import com.devtools.uploadmime.UploadMimePolicy;
import com.devtools.uploadmime.UploadMimeRequest;
import com.devtools.uploadmime.UploadMimeResult;
import com.devtools.uploadmime.UploadMimeService;

class UploadMimeBoundaryTest {

    @Test
    void testError_ProbeDepthExceeded() {
        Set<String> allowedExt = new HashSet<>();
        allowedExt.add("zip");
        Set<String> allowedMime = new HashSet<>();
        allowedMime.add("application/zip");

        UploadMimePolicy strictPolicy = new UploadMimePolicy(
                "test-1.0",
                "test-2024",
                allowedExt,
                allowedMime,
                1024 * 1024L,
                10,
                1
        );

        UploadMimeService service = new UploadMimeService(strictPolicy);

        byte[] zipHeader = new byte[]{0x50, 0x4B, 0x03, 0x04};
        UploadMimeRequest request = new UploadMimeRequest(
                "nested.zip",
                "application/zip",
                1024L,
                zipHeader,
                null
        );

        UploadMimeException ex = assertThrows(UploadMimeException.class, () -> service.check(request));
        assertEquals("PROBE_DEPTH_EXCEEDED", ex.getErrorCode());
        assertTrue(ex.getErrorDetail().contains("Maximum probe depth"));
    }

    @Test
    void testExtensionCaseInsensitive() {
        assertEquals("png", UploadMimeMagicRegistry.normalizeExtension("PNG"));
        assertEquals("png", UploadMimeMagicRegistry.normalizeExtension(".PNG"));
        assertEquals("png", UploadMimeMagicRegistry.normalizeExtension(" .Png "));
    }

    @Test
    void testMimeTypeCaseInsensitive() {
        assertEquals("image/png", UploadMimeMagicRegistry.normalizeMimeType("IMAGE/PNG"));
        assertEquals("image/png", UploadMimeMagicRegistry.normalizeMimeType("image/png; charset=utf-8"));
    }

    @Test
    void testExtractExtension() {
        assertEquals("png", UploadMimeMagicRegistry.extractExtension("test.png"));
        assertEquals("gz", UploadMimeMagicRegistry.extractExtension("archive.tar.gz"));
        assertNull(UploadMimeMagicRegistry.extractExtension("noextension"));
        assertNull(UploadMimeMagicRegistry.extractExtension("trailingdot."));
    }

    @Test
    void testMimeExtensionConsistency() {
        assertTrue(UploadMimeMagicRegistry.areMimeAndExtensionConsistent("image/png", "png"));
        assertTrue(UploadMimeMagicRegistry.areMimeAndExtensionConsistent("image/jpeg", "jpg"));
        assertTrue(UploadMimeMagicRegistry.areMimeAndExtensionConsistent("application/pdf", "pdf"));
        assertFalse(UploadMimeMagicRegistry.areMimeAndExtensionConsistent("image/png", "jpg"));
    }

    @Test
    void testAllowedExtensions() {
        Set<String> allowed = UploadMimeMagicRegistry.getAllowedExtensions();
        assertTrue(allowed.contains("png"));
        assertTrue(allowed.contains("jpg"));
        assertTrue(allowed.contains("pdf"));
        assertTrue(allowed.contains("zip"));
        assertFalse(allowed.contains("exe"));
    }

    @Test
    void testDefaultPolicyValues() {
        UploadMimePolicy policy = UploadMimePolicy.defaultPolicy();
        assertEquals("1.0.0", policy.policyVersion());
        assertEquals("2024.01", policy.magicTableVersion());
        assertEquals(100 * 1024 * 1024L, policy.maxContentLengthBytes());
        assertEquals(50, policy.maxChunkCount());
        assertEquals(3, policy.maxProbeDepth());
    }

    @Test
    void testMagicDetectionPng() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        assertEquals("image/png", UploadMimeMagicRegistry.detectMimeType(pngHeader));
    }

    @Test
    void testMagicDetectionJpeg() {
        byte[] jpegHeader = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        assertEquals("image/jpeg", UploadMimeMagicRegistry.detectMimeType(jpegHeader));
    }

    @Test
    void testMagicDetectionPdf() {
        byte[] pdfHeader = new byte[]{0x25, 0x50, 0x44, 0x46};
        assertEquals("application/pdf", UploadMimeMagicRegistry.detectMimeType(pdfHeader));
    }

    @Test
    void testMagicDetectionUnknown() {
        byte[] unknownHeader = new byte[]{0x00, 0x01, 0x02, 0x03};
        assertNull(UploadMimeMagicRegistry.detectMimeType(unknownHeader));
    }

    @Test
    void testMagicDetectionShortHeader() {
        byte[] shortHeader = new byte[]{0x01, 0x02, 0x03};
        assertNull(UploadMimeMagicRegistry.detectMimeType(shortHeader));
    }

    @Test
    void testServiceWithCustomPolicy() {
        Set<String> allowedExt = new HashSet<>();
        allowedExt.add("png");
        Set<String> allowedMime = new HashSet<>();
        allowedMime.add("image/png");

        UploadMimePolicy customPolicy = new UploadMimePolicy(
                "custom-1.0",
                "custom-2024",
                allowedExt,
                allowedMime,
                512L,
                5,
                2
        );

        UploadMimeService service = new UploadMimeService(customPolicy);
        assertEquals("custom-1.0", service.getPolicy().policyVersion());
    }

    @Test
    void testError_NullHeader() {
        UploadMimeService service = new UploadMimeService();
        UploadMimeRequest request = new UploadMimeRequest(
                "test.png",
                "image/png",
                1024L,
                null,
                null
        );

        UploadMimeException ex = assertThrows(UploadMimeException.class, () -> service.check(request));
        assertEquals("INVALID_HEADER", ex.getErrorCode());
    }

    @Test
    void testError_NegativeContentLength() {
        UploadMimeService service = new UploadMimeService();
        byte[] pngHeader = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        UploadMimeRequest request = new UploadMimeRequest(
                "test.png",
                "image/png",
                -1L,
                pngHeader,
                null
        );

        UploadMimeException ex = assertThrows(UploadMimeException.class, () -> service.check(request));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }
}
