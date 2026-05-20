package com.devtools.ipv6addr.test;

import com.devtools.ipv6addr.Ipv6ParseController;
import com.devtools.ipv6addr.Ipv6ParseService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(Ipv6ParseController.class)
@Import(Ipv6ParseService.class)
public class Ipv6ParseControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    public void testParseSuccess() throws Exception {
        String requestBody = "{\"address\":\"2001:db8::1\",\"enumerateRange\":false}";

        mockMvc.perform(post("/api/ipv6/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.compressedAddress").value("2001:db8::1"))
                .andExpect(jsonPath("$.data.prefixLength").value(128));
    }

    @Test
    public void testParseWithPrefix() throws Exception {
        String requestBody = "{\"address\":\"2001:db8::/112\",\"enumerateRange\":false}";

        mockMvc.perform(post("/api/ipv6/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.prefixLength").value(112))
                .andExpect(jsonPath("$.data.totalAddresses").value(65536L));
    }

    @Test
    public void testParseInvalidAddress() throws Exception {
        String requestBody = "{\"address\":\"invalid-address\",\"enumerateRange\":false}";

        mockMvc.perform(post("/api/ipv6/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").exists());
    }

    @Test
    public void testContainsSuccess() throws Exception {
        mockMvc.perform(post("/api/ipv6/contains")
                .param("network", "2001:db8::/32")
                .param("address", "2001:db8::1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(true));
    }

    @Test
    public void testBatchParseSuccess() throws Exception {
        String requestBody = """
            {
              "items": [
                {"address":"2001:db8::1","enumerateRange":false},
                {"address":"fe80::1","enumerateRange":false}
              ],
              "failFast": false
            }
            """;

        mockMvc.perform(post("/api/ipv6/batch/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(true))
                .andExpect(jsonPath("$.data.totalCount").value(2));
    }

    @Test
    public void testBatchParsePartialFailure() throws Exception {
        String requestBody = """
            {
              "items": [
                {"address":"2001:db8::1","enumerateRange":false},
                {"address":"invalid-address","enumerateRange":false},
                {"address":"fe80::1","enumerateRange":false}
              ],
              "failFast": false
            }
            """;

        mockMvc.perform(post("/api/ipv6/batch/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.allSuccess").value(false))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.failureCount").value(1));
    }

    @Test
    public void testEnumerateTooLarge() throws Exception {
        String requestBody = "{\"address\":\"2001:db8::/64\",\"enumerateRange\":true}";

        mockMvc.perform(post("/api/ipv6/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("ENUMERATE_TOO_LARGE"));
    }

    @Test
    public void testInvalidPrefix() throws Exception {
        String requestBody = "{\"address\":\"2001:db8::/129\",\"enumerateRange\":false}";

        mockMvc.perform(post("/api/ipv6/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("INVALID_PREFIX"))
                .andExpect(jsonPath("$.errorComponent").value("prefix"));
    }

    @Test
    public void testZoneIdNotAllowed() throws Exception {
        String requestBody = "{\"address\":\"fe80::1%eth0\",\"enumerateRange\":false}";

        mockMvc.perform(post("/api/ipv6/parse")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("ZONE_ID_NOT_ALLOWED"));
    }
}
