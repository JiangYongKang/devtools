package com.devtools.pemview.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.devtools.pemview.PemViewApiRequest;

@SpringBootTest
@AutoConfigureMockMvc
class PemViewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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


    @Test
    void testParseSuccess() throws Exception {
        PemViewApiRequest request = new PemViewApiRequest(TEST_CERT_PEM);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/pemview/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.chainLength").value(1))
                .andExpect(jsonPath("$.data.parsedPrivateKeyPresent").value(false))
                .andExpect(jsonPath("$.data.truncated").value(false))
                .andExpect(jsonPath("$.data.certificates[0].chainIndex").value(0))
                .andExpect(jsonPath("$.data.certificates[0].pemType").value("CERTIFICATE"))
                .andExpect(jsonPath("$.data.certificates[0].publicKeyAlgorithm").value("RSA"))
                .andExpect(jsonPath("$.data.certificates[0].publicKeyBitLength").value(2048))
                .andExpect(jsonPath("$.data.certificates[0].parsingError").doesNotExist());
    }

    @Test
    void testParseWithPrivateKeyPresent() throws Exception {
        String pemWithPrivateKey = TEST_CERT_PEM + """
                
                -----BEGIN RSA PRIVATE KEY-----
                MIIEowIBAAKCAQEA
                -----END RSA PRIVATE KEY-----
                """;
        PemViewApiRequest request = new PemViewApiRequest(pemWithPrivateKey);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/pemview/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.parsedPrivateKeyPresent").value(true));
    }

    @Test
    void testErrorEmptyInput() throws Exception {
        PemViewApiRequest request = new PemViewApiRequest("");
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/pemview/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("EMPTY_INPUT"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testErrorNoCertificateBlock() throws Exception {
        String pem = """
                -----BEGIN PRIVATE KEY-----
                MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQC7
                -----END PRIVATE KEY-----
                """;
        PemViewApiRequest request = new PemViewApiRequest(pem);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/pemview/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("NO_CERTIFICATE_BLOCK"))
                .andExpect(jsonPath("$.errorMessage").exists());
    }

    @Test
    void testErrorMalformedPem() throws Exception {
        String pem = """
                -----BEGIN CERTIFICATE-----
                MIIEfjCCAmegAwIBAgIUbHm7c5d5e5f5e5f5e5f5e5f5e5e5w
                """;
        PemViewApiRequest request = new PemViewApiRequest(pem);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/pemview/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("MALFORMED_PEM"));
    }

    @Test
    void testInvalidBase64ReturnsPartialResult() throws Exception {
        String pem = """
                -----BEGIN CERTIFICATE-----
                @@@INVALID@@@BASE64@@@CONTENT@@@
                -----END CERTIFICATE-----
                """;
        PemViewApiRequest request = new PemViewApiRequest(pem);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/pemview/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.chainLength").value(1))
                .andExpect(jsonPath("$.data.certificates[0].parsingError").exists());
    }

    @Test
    void testResponseContainsComplianceNote() throws Exception {
        PemViewApiRequest request = new PemViewApiRequest(TEST_CERT_PEM);
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/pemview/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.complianceNote").exists())
                .andExpect(jsonPath("$.data.complianceNote").isNotEmpty());
    }

    @Test
    void testChainTruncation() throws Exception {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            sb.append(TEST_CERT_PEM).append("\n");
        }
        PemViewApiRequest request = new PemViewApiRequest(sb.toString());
        String jsonRequest = objectMapper.writeValueAsString(request);

        mockMvc.perform(post("/api/pemview/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonRequest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.truncated").value(true))
                .andExpect(jsonPath("$.data.chainLength").value(10))
                .andExpect(jsonPath("$.data.parsingWarning").exists());
    }
}
