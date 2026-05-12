package com.devtools.pemview.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.pemview.PemViewException;
import com.devtools.pemview.PemViewRequest;
import com.devtools.pemview.PemViewResult;
import com.devtools.pemview.PemViewService;

class PemViewServiceErrorTest {

    private PemViewService service;

    @BeforeEach
    void setUp() {
        service = new PemViewService();
    }

    @Test
    void testNullRequest() {
        PemViewException exception = assertThrows(PemViewException.class, () -> service.parse(null));
        assertEquals("NULL_INPUT", exception.getErrorCode());
    }

    @Test
    void testNullPem() {
        PemViewRequest request = PemViewRequest.withDefaults(null);
        PemViewException exception = assertThrows(PemViewException.class, () -> service.parse(request));
        assertEquals("EMPTY_INPUT", exception.getErrorCode());
    }

    @Test
    void testEmptyPem() {
        PemViewRequest request = PemViewRequest.withDefaults("");
        PemViewException exception = assertThrows(PemViewException.class, () -> service.parse(request));
        assertEquals("EMPTY_INPUT", exception.getErrorCode());
    }

    @Test
    void testBlankPem() {
        PemViewRequest request = PemViewRequest.withDefaults("   \n  \t  ");
        PemViewException exception = assertThrows(PemViewException.class, () -> service.parse(request));
        assertEquals("EMPTY_INPUT", exception.getErrorCode());
    }

    @Test
    void testNoCertificateBlock() {
        String pem = """
                -----BEGIN PRIVATE KEY-----
                MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQC7
                -----END PRIVATE KEY-----
                """;
        PemViewRequest request = PemViewRequest.withDefaults(pem);
        PemViewException exception = assertThrows(PemViewException.class, () -> service.parse(request));
        assertEquals("NO_CERTIFICATE_BLOCK", exception.getErrorCode());
    }

    @Test
    void testMalformedPemMissingEnd() {
        String pem = """
                -----BEGIN CERTIFICATE-----
                MIIEfjCCAmegAwIBAgIUbHm7c5d5e5f5e5f5e5f5e5f5e5e5w
                MA0GCSqGSIb3DQEBCwUAMBQxEjAQBgNVBAMMCWxvY2FsaG9zdDAeFw0yNDAxMDEx
                """;
        PemViewRequest request = PemViewRequest.withDefaults(pem);
        PemViewException exception = assertThrows(PemViewException.class, () -> service.parse(request));
        assertEquals("MALFORMED_PEM", exception.getErrorCode());
    }

    @Test
    void testInputTooLarge() {
        StringBuilder sb = new StringBuilder();
        sb.append("-----BEGIN CERTIFICATE-----\n");
        while (sb.length() < 1024 * 1024 + 100) {
            sb.append("MIIEfjCCAmegAwIBAgIUbHm7c5d5e5f5e5f5e5f5e5f5e5e5w\n");
        }
        sb.append("\n-----END CERTIFICATE-----\n");
        PemViewRequest request = PemViewRequest.withDefaults(sb.toString());
        PemViewException exception = assertThrows(PemViewException.class, () -> service.parse(request));
        assertEquals("INPUT_TOO_LARGE", exception.getErrorCode());
    }

    @Test
    void testInvalidBase64Content() {
        String pem = """
                -----BEGIN CERTIFICATE-----
                @@@INVALID@@@BASE64@@@CONTENT@@@
                -----END CERTIFICATE-----
                """;
        PemViewRequest request = PemViewRequest.withDefaults(pem);
        PemViewResult result = service.parse(request);
        assertEquals(1, result.chainLength());
        assertEquals(1, result.certificates().size());
        assertNotNull(result.certificates().get(0).parsingError());
    }

    @Test
    void testUnsupportedPemType() {
        String pem = """
                -----BEGIN NEW CERTIFICATE REQUEST-----
                MIICzDCCAbQCAQAwgagxCzAJBgNVBAYTAlVTMRMwEQYDVQQIEwpDYWxpZm9ybmlh
                -----END NEW CERTIFICATE REQUEST-----
                """;
        PemViewRequest request = PemViewRequest.withDefaults(pem);
        PemViewException exception = assertThrows(PemViewException.class, () -> service.parse(request));
        assertEquals("NO_CERTIFICATE_BLOCK", exception.getErrorCode());
    }

    @Test
    void testEmptyBase64Content() {
        String pem = """
                -----BEGIN CERTIFICATE-----

                -----END CERTIFICATE-----
                """;
        PemViewRequest request = PemViewRequest.withDefaults(pem);
        PemViewResult result = service.parse(request);
        assertEquals(1, result.chainLength());
        assertNotNull(result.certificates().get(0).parsingError());
    }

    @Test
    void testOutputDeterministicOnError() {
        String malformedPem = """
                -----BEGIN CERTIFICATE-----
                INVALID_BASE64_CONTENT
                -----END CERTIFICATE-----
                """;
        PemViewRequest request = PemViewRequest.withDefaults(malformedPem);
        PemViewResult result1 = service.parse(request);
        PemViewResult result2 = service.parse(request);

        assertEquals(result1.chainLength(), result2.chainLength());
        assertEquals(result1.parsedPrivateKeyPresent(), result2.parsedPrivateKeyPresent());
        assertEquals(result1.certificates().get(0).parsingError(),
                result2.certificates().get(0).parsingError());
    }
}
