package com.devtools.tlsfp.test;

import com.devtools.tlsfp.TlsFingerprintService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class TlsFingerprintControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TlsFingerprintService service;

    @Test
    public void testGenerateFingerprint_Success() throws Exception {
        String requestBody = """
            {
                "protocolVersion": "TLSv1.2",
                "cipherSuites": [10, 47, 53],
                "extensionTypes": [0, 11, 10, 35],
                "supportedGroups": [23, 24],
                "ecPointFormats": [0],
                "sigAlgs": "040308040401",
                "alpnProtocols": "h2"
            }
            """;

        mockMvc.perform(post("/api/tls-fingerprint/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.policyVersion").value("TLFP-v1.0"))
                .andExpect(jsonPath("$.fingerprintKey").exists());
    }

    @Test
    public void testGenerateFingerprint_IncompleteHandshake() throws Exception {
        String requestBody = """
            {
                "protocolVersion": "",
                "cipherSuites": [],
                "extensionTypes": []
            }
            """;

        mockMvc.perform(post("/api/tls-fingerprint/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INCOMPLETE_HANDSHAKE"));
    }

    @Test
    public void testGetLibraryStatus() throws Exception {
        mockMvc.perform(get("/api/tls-fingerprint/library/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.policyVersion").value("TLFP-v1.0"))
                .andExpect(jsonPath("$.isEmpty").value(true));
    }

    @Test
    public void testClearLibrary() throws Exception {
        mockMvc.perform(delete("/api/tls-fingerprint/library"))
                .andExpect(status().isNoContent());
    }

    @Test
    public void testImportFingerprints_PartialFailure() throws Exception {
        String requestBody = """
            [
                {
                    "fingerprintKey": "abcdef1234567890",
                    "policyVersion": "TLFP-v1.0",
                    "description": "Chrome Browser",
                    "category": "browser",
                    "createdAt": 1234567890
                },
                {
                    "fingerprintKey": "invalid",
                    "policyVersion": "TLFP-v1.0",
                    "description": "Invalid",
                    "category": "test",
                    "createdAt": 1234567890
                }
            ]
            """;

        mockMvc.perform(post("/api/tls-fingerprint/library/import")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successCount").value(1))
                .andExpect(jsonPath("$.failedCount").value(1));
    }
}
