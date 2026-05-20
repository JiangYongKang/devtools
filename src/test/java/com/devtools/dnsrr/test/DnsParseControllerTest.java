package com.devtools.dnsrr.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.devtools.dnsrr.DnsParseController;
import com.devtools.dnsrr.DnsParseService;

@WebMvcTest(DnsParseController.class)
@Import(DnsParseService.class)
class DnsParseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testParseSingleARecord() throws Exception {
        String requestBody = """
            {
                "zoneLine": "www 3600 IN A 192.168.1.1",
                "origin": "example.com."
            }
            """;

        mockMvc.perform(post("/api/dnsparse/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.type").value("A"))
                .andExpect(jsonPath("$.data.owner").value("www"))
                .andExpect(jsonPath("$.data.rdata").value("192.168.1.1"));
    }

    @Test
    void testParseSingleMxRecord() throws Exception {
        String requestBody = """
            {
                "zoneLine": "@ 3600 IN MX 10 mail.example.com.",
                "origin": "example.com."
            }
            """;

        mockMvc.perform(post("/api/dnsparse/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.type").value("MX"));
    }

    @Test
    void testParseSingleUnsupportedType() throws Exception {
        String requestBody = """
            {
                "zoneLine": "www 3600 IN SOA ns1.example.com. admin.example.com. 1 3600 1800 604800 86400",
                "origin": "example.com."
            }
            """;

        mockMvc.perform(post("/api/dnsparse/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNSUPPORTED_TYPE"));
    }

    @Test
    void testBatchParseSuccess() throws Exception {
        String requestBody = """
            {
                "zoneLines": [
                    "www 3600 IN A 192.168.1.1",
                    "mail 3600 IN A 192.168.1.2",
                    "@ 3600 IN MX 10 mail.example.com."
                ],
                "origin": "example.com.",
                "failFast": false
            }
            """;

        mockMvc.perform(post("/api/dnsparse/batch/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(3))
                .andExpect(jsonPath("$.data.errorCount").value(0));
    }

    @Test
    void testBatchParseWithConflicts() throws Exception {
        String requestBody = """
            {
                "zoneLines": [
                    "www 3600 IN CNAME server.example.com.",
                    "www 3600 IN A 192.168.1.1"
                ],
                "origin": "example.com.",
                "failFast": false
            }
            """;

        mockMvc.perform(post("/api/dnsparse/batch/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.conflicts").isArray())
                .andExpect(jsonPath("$.data.conflicts.length()").value(1))
                .andExpect(jsonPath("$.data.conflicts[0].conflictType").value("CNAME_WITH_OTHER_TYPE"));
    }

    @Test
    void testBatchParseWithErrors() throws Exception {
        String requestBody = """
            {
                "zoneLines": [
                    "www 3600 IN A 192.168.1.1",
                    "invalid record line",
                    "mail 3600 IN A 192.168.1.2"
                ],
                "origin": "example.com.",
                "failFast": false
            }
            """;

        mockMvc.perform(post("/api/dnsparse/batch/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.errorCount").value(1))
                .andExpect(jsonPath("$.data.errors[0].entryIndex").value(1));
    }

    @Test
    void testBatchParseFailFast() throws Exception {
        String requestBody = """
            {
                "zoneLines": [
                    "www 3600 IN A 192.168.1.1",
                    "invalid record line",
                    "mail 3600 IN A 192.168.1.2"
                ],
                "origin": "example.com.",
                "failFast": true
            }
            """;

        mockMvc.perform(post("/api/dnsparse/batch/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(1))
                .andExpect(jsonPath("$.data.errorCount").value(1));
    }

    @Test
    void testGetConfig() throws Exception {
        mockMvc.perform(get("/api/dnsparse/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.maxRecordsPerRequest").value(100))
                .andExpect(jsonPath("$.data.maxRdataLength").value(4096))
                .andExpect(jsonPath("$.data.maxTxtCharacterString").value(255))
                .andExpect(jsonPath("$.data.defaultTtl").value(3600));
    }

    @Test
    void testParseTxtRecord() throws Exception {
        String requestBody = """
            {
                "zoneLine": "@ 3600 IN TXT \\"v=spf1 include:example.com ~all\\"",
                "origin": "example.com."
            }
            """;

        mockMvc.perform(post("/api/dnsparse/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.type").value("TXT"))
                .andExpect(jsonPath("$.data.summary").exists());
    }
}
