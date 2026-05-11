package com.devtools.cidrparse.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CidrParseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testParseSuccess() throws Exception {
        String requestBody = "{\"cidr\": \"192.168.1.0/24\"}";

        mockMvc.perform(post("/api/cidrparse/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.networkAddress").value("192.168.1.0"))
                .andExpect(jsonPath("$.data.broadcastAddress").value("192.168.1.255"))
                .andExpect(jsonPath("$.data.prefixLength").value(24))
                .andExpect(jsonPath("$.data.totalAddresses").value(256))
                .andExpect(jsonPath("$.errorCode").doesNotExist());
    }

    @Test
    void testParseErrorInvalidPrefix() throws Exception {
        String requestBody = "{\"cidr\": \"192.168.1.0/33\"}";

        mockMvc.perform(post("/api/cidrparse/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PREFIX"))
                .andExpect(jsonPath("$.errorComponent").value("prefix"))
                .andExpect(jsonPath("$.errorMessage", containsString("Prefix")));
    }

    @Test
    void testParseErrorHostBitsNonZero() throws Exception {
        String requestBody = "{\"cidr\": \"192.168.1.100/24\"}";

        mockMvc.perform(post("/api/cidrparse/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("HOST_BITS_NON_ZERO"))
                .andExpect(jsonPath("$.errorComponent").value("address"))
                .andExpect(jsonPath("$.errorMessage", containsString("192.168.1.0/24")));
    }

    @Test
    void testBatchParseSuccess() throws Exception {
        String requestBody = "{\"items\": [" +
                "{\"cidr\": \"192.168.1.0/24\"}, " +
                "{\"cidr\": \"10.0.0.0/8\"}" +
                "], \"failFast\": false}";

        mockMvc.perform(post("/api/cidrparse/batch/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(2))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.items[0].result.networkAddress").value("192.168.1.0"))
                .andExpect(jsonPath("$.data.items[1].result.networkAddress").value("10.0.0.0"));
    }

    @Test
    void testBatchParseWithError() throws Exception {
        String requestBody = "{\"items\": [" +
                "{\"cidr\": \"192.168.1.0/24\"}, " +
                "{\"cidr\": \"192.168.1.500/24\"}, " +
                "{\"cidr\": \"172.16.0.0/16\"}" +
                "], \"failFast\": false}";

        mockMvc.perform(post("/api/cidrparse/batch/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.failureCount").value(1))
                .andExpect(jsonPath("$.data.items[1].errorCode").value("INVALID_ADDRESS_OCTET"));
    }

    @Test
    void testParseEnumerateRange() throws Exception {
        String requestBody = "{\"cidr\": \"192.168.1.248/29\", \"enumerateRange\": true}";

        mockMvc.perform(post("/api/cidrparse/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.enumeratedRange", hasSize(8)))
                .andExpect(jsonPath("$.data.enumeratedRange[0]").value("192.168.1.248"))
                .andExpect(jsonPath("$.data.enumeratedRange[7]").value("192.168.1.255"));
    }
}
