package com.devtools.pemview.test;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.pemview.PemViewRequest;
import com.devtools.pemview.PemViewResult;
import com.devtools.pemview.PemViewService;

class PemViewServiceSuccessTest {

    private PemViewService service;

    private static final String TEST_CERT_PEM = """
            -----BEGIN CERTIFICATE-----
            MIIDdTCCAl2gAwIBAgIIbRx9Mzfk+R8wDQYJKoZIhvcNAQEMBQAwaTELMAkGA1UE
            BhMCVVMxEjAQBgNVBAgTCVRlc3RTdGF0ZTERMA8GA1UEBxMIVGVzdENpdHkxEDAO
            BgNVBAoTB1Rlc3RPcmcxDTALBgNVBAsTBFRlc3QxEjAQBgNVBAMTCWxvY2FsaG9z
            dDAeFw0yNjA1MTIwMzAzMDFaFw0yNzA1MTIwMzAzMDFaMGkxCzAJBgNVBAYTAlVT
            MRIwEAYDVQQIEwlUZXN0U3RhdGUxETAPBgNVBAcTCFRlc3RDaXR5MRAwDgYDVQQK
            EwdUZXN0T3JnMQ0wCwYDVQQLEwRUZXN0MRIwEAYDVQQDEwlsb2NhbGhvc3QwggEi
            MA0GCSqGSIb3DQEBAQUAA4IBDwAwggEKAoIBAQCqZMQOzm/FmB+TE0E9BoBaApwl
            sK3QdU01QuqgqSfmhVdIET8ufM7nTKw54V4teYZdO2rKAFNOGX7bJWSqkJ4JB0bo
            +qMJ8ubcKdU4JEs9APzjJow5Ho2pkYAi+dAZuAeqCO5LQA3WG5KeOfxABvtgZzra
            nOc2T0of4SKlQ53DmkN0HPiC9RhkGH2UCXPjYPicMBFPN24MSt+PlujEaEqT/9Bq
            SlQDkdEwEKlAeAm0WQHmwPzum8lGhdUIOvtzyWc7RKR8buu8LiIE6mlLOrmLA6AK
            Eu3kMNar6j5vcA0f3itKaPk8ehkchZkCAJ6/ZXuGfSyUkyZwmqPeoLXwCwzBAgMB
            AAGjITAfMB0GA1UdDgQWBBRq1ia8RmmJPc+bNOrcokE2RNQYjTANBgkqhkiG9w0B
            AQwFAAOCAQEAm1bIxJiVy2WPuAB+XQIXvyBKneIoQkACqFXzQ1gxRSfiIKQUACm2
            CYFZHKCwNFD/1yDSEtP5jEXNbLltMw7wecxCumf9apEkLo/Q0KtGxmhFHBtl0wde
            MFA0xvMYMVcTKtEkTVjsCN7rAAX2kdRJRv3vqNrUpDkMEVLcYy2wpbS/JozvKQcv
            KGPIdmCqf7gHYMMoDF7hYcXBhMS4LqZGo0FK83RfhZztiFxRfOAjtTnF79uXnPHb
            gA4ppSuFFrGWvXLZkBKgTa9JPhUGPxwyrzkA6n4ze4/VkrTXP6i/DtrSlOytNfmn
            3J/CL4X0zYi5s3kfLqxULUw19ew01jGkmA==
            -----END CERTIFICATE-----
            """;


    @BeforeEach
    void setUp() {
        service = new PemViewService();
    }

    @Test
    void testParseSingleCertificate() {
        PemViewRequest request = PemViewRequest.withDefaults(TEST_CERT_PEM);
        PemViewResult result = service.parse(request);

        assertEquals(1, result.chainLength());
        assertTrue(result.inputByteCount() > 0);
        assertFalse(result.parsedPrivateKeyPresent());
        assertFalse(result.truncated());
        assertNotNull(result.complianceNote());
        assertNotNull(result.certificates());
        assertEquals(1, result.certificates().size());
    }

    @Test
    void testCertificateSummaryFields() {
        PemViewRequest request = PemViewRequest.withDefaults(TEST_CERT_PEM);
        PemViewResult result = service.parse(request);

        PemViewResult.CertificateSummary cert = result.certificates().get(0);

        assertEquals(0, cert.chainIndex());
        assertEquals("CERTIFICATE", cert.pemType());
        assertNotNull(cert.serialNumber());
        assertFalse(cert.serialNumber().isEmpty());
        assertNotNull(cert.signatureAlgorithm());
        assertNotNull(cert.subject());
        assertTrue(cert.subject().contains("CN=localhost"));
        assertNotNull(cert.issuer());
        assertTrue(cert.issuer().contains("CN=localhost"));
        assertNotNull(cert.notBefore());
        assertTrue(cert.notBefore().startsWith("2026-05-12"));
        assertNotNull(cert.notAfter());
        assertTrue(cert.notAfter().startsWith("2027-05-12"));
        assertEquals("RSA", cert.publicKeyAlgorithm());
        assertEquals(2048, cert.publicKeyBitLength());
        assertEquals(0, cert.keyUsage().size());
        assertEquals(0, cert.extendedKeyUsage().size());
        assertNotNull(cert.subjectAlternativeNames());
        assertTrue(cert.extensionCount() > 0);
        assertFalse(cert.criticalExtensionsTruncated());
        assertNull(cert.parsingError());
    }

    @Test
    void testOutputDeterministic() {
        PemViewRequest request = PemViewRequest.withDefaults(TEST_CERT_PEM);
        PemViewResult result1 = service.parse(request);
        PemViewResult result2 = service.parse(request);

        assertEquals(result1.chainLength(), result2.chainLength());
        assertEquals(result1.inputByteCount(), result2.inputByteCount());
        assertEquals(result1.certificates().get(0).serialNumber(),
                result2.certificates().get(0).serialNumber());
        assertEquals(result1.certificates().get(0).subject(),
                result2.certificates().get(0).subject());
        assertEquals(result1.certificates().get(0).notBefore(),
                result2.certificates().get(0).notBefore());
    }

    @Test
    void testMultipleCallsSameResult() {
        PemViewRequest request = PemViewRequest.withDefaults(TEST_CERT_PEM);
        for (int i = 0; i < 5; i++) {
            PemViewResult result = service.parse(request);
            assertEquals(1, result.chainLength());
            assertEquals("localhost", extractCN(result.certificates().get(0).subject()));
        }
    }

    @Test
    void testPrivateKeyDetectedButNotParsed() {
        String pemWithPrivateKey = TEST_CERT_PEM + """
                
                -----BEGIN RSA PRIVATE KEY-----
                MIIEowIBAAKCAQEA
                -----END RSA PRIVATE KEY-----
                """;
        PemViewRequest request = PemViewRequest.withDefaults(pemWithPrivateKey);
        PemViewResult result = service.parse(request);

        assertTrue(result.parsedPrivateKeyPresent());
        assertEquals(1, result.chainLength());
    }

    @Test
    void testX509CertificateType() {
        String pem = """
                -----BEGIN X509 CERTIFICATE-----
                MIIDdTCCAl2gAwIBAgIIbRx9Mzfk+R8wDQYJKoZIhvcNAQEMBQAwaTELMAkGA1UE
                BhMCVVMxEjAQBgNVBAgTCVRlc3RTdGF0ZTERMA8GA1UEBxMIVGVzdENpdHkxEDAO
                BgNVBAoTB1Rlc3RPcmcxDTALBgNVBAsTBFRlc3QxEjAQBgNVBAMTCWxvY2FsaG9z
                dDAeFw0yNjA1MTIwMzAzMDFaFw0yNzA1MTIwMzAzMDFaMGkxCzAJBgNVBAYTAlVT
                MRIwEAYDVQQIEwlUZXN0U3RhdGUxETAPBgNVBAcTCFRlc3RDaXR5MRAwDgYDVQQK
                EwdUZXN0T3JnMQ0wCwYDVQQLEwRUZXN0MRIwEAYDVQQDEwlsb2NhbGhvc3QwggEi
                MA0GCSqGSIb3DQEBAQUAA4IBDwAwggEKAoIBAQCqZMQOzm/FmB+TE0E9BoBaApwl
                sK3QdU01QuqgqSfmhVdIET8ufM7nTKw54V4teYZdO2rKAFNOGX7bJWSqkJ4JB0bo
                +qMJ8ubcKdU4JEs9APzjJow5Ho2pkYAi+dAZuAeqCO5LQA3WG5KeOfxABvtgZzra
                nOc2T0of4SKlQ53DmkN0HPiC9RhkGH2UCXPjYPicMBFPN24MSt+PlujEaEqT/9Bq
                SlQDkdEwEKlAeAm0WQHmwPzum8lGhdUIOvtzyWc7RKR8buu8LiIE6mlLOrmLA6AK
                Eu3kMNar6j5vcA0f3itKaPk8ehkchZkCAJ6/ZXuGfSyUkyZwmqPeoLXwCwzBAgMB
                AAGjITAfMB0GA1UdDgQWBBRq1ia8RmmJPc+bNOrcokE2RNQYjTANBgkqhkiG9w0B
                AQwFAAOCAQEAm1bIxJiVy2WPuAB+XQIXvyBKneIoQkACqFXzQ1gxRSfiIKQUACm2
                CYFZHKCwNFD/1yDSEtP5jEXNbLltMw7wecxCumf9apEkLo/Q0KtGxmhFHBtl0wde
                MFA0xvMYMVcTKtEkTVjsCN7rAAX2kdRJRv3vqNrUpDkMEVLcYy2wpbS/JozvKQcv
                KGPIdmCqf7gHYMMoDF7hYcXBhMS4LqZGo0FK83RfhZztiFxRfOAjtTnF79uXnPHb
                gA4ppSuFFrGWvXLZkBKgTa9JPhUGPxwyrzkA6n4ze4/VkrTXP6i/DtrSlOytNfmn
                3J/CL4X0zYi5s3kfLqxULUw19ew01jGkmA==
                -----END X509 CERTIFICATE-----
                """;
        PemViewRequest request = PemViewRequest.withDefaults(pem);
        PemViewResult result = service.parse(request);

        assertEquals(1, result.chainLength());
        assertEquals("X509 CERTIFICATE", result.certificates().get(0).pemType());
    }

    @Test
    void testExtraWhitespace() {
        String pemWithWhitespace = "   \n  " + TEST_CERT_PEM + "  \n\n  ";
        PemViewRequest request = PemViewRequest.withDefaults(pemWithWhitespace);
        PemViewResult result = service.parse(request);

        assertEquals(1, result.chainLength());
    }

    @Test
    void testMultipleCertificatesTruncation() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            sb.append(TEST_CERT_PEM).append("\n");
        }
        PemViewRequest request = PemViewRequest.withDefaults(sb.toString());
        PemViewResult result = service.parse(request);

        assertTrue(result.truncated());
        assertEquals(10, result.chainLength());
        assertNotNull(result.parsingWarning());
        assertTrue(result.parsingWarning().contains("10"));
    }

    @Test
    void testExtensionsPresent() {
        PemViewRequest request = PemViewRequest.withDefaults(TEST_CERT_PEM);
        PemViewResult result = service.parse(request);

        PemViewResult.CertificateSummary cert = result.certificates().get(0);
        assertTrue(cert.extensionCount() > 0);
        assertFalse(cert.extensions().isEmpty());

        boolean foundSKI = false;
        for (PemViewResult.ExtensionSummary ext : cert.extensions()) {
            if ("SubjectKeyIdentifier".equals(ext.name())) {
                foundSKI = true;
                assertEquals("2.5.29.14", ext.oid());
                assertEquals("keyIdentifier_present", ext.valueSummary());
            }
        }
        assertTrue(foundSKI);
    }

    private String extractCN(String subject) {
        if (subject == null)
            return null;
        String[] parts = subject.split(",");
        for (String part : parts) {
            if (part.trim().startsWith("CN=")) {
                return part.trim().substring(3);
            }
        }
        return null;
    }
}
