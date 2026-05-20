package com.devtools.asnlookup.test;

import com.devtools.asnlookup.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AsnLookupController.class)
public class AsnLookupControllerTest {

    @TestConfiguration
    static class TestConfig {
        @Bean
        public AsnLookupService asnLookupService() {
            return new AsnLookupService();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    public void testGetByAsn_Found() throws Exception {
        mockMvc.perform(get("/api/asn-lookup/asn/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asn").value(1))
                .andExpect(jsonPath("$.name").value("Level 3 Communications"));
    }

    @Test
    public void testGetByAsn_NotFound() throws Exception {
        mockMvc.perform(get("/api/asn-lookup/asn/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.registered").value(false));
    }

    @Test
    public void testGetByAsn_InvalidRange() throws Exception {
        mockMvc.perform(get("/api/asn-lookup/asn/4294967295"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.rangeType").value("RESERVED"));
    }

    @Test
    public void testSearchByKeyword() throws Exception {
        mockMvc.perform(get("/api/asn-lookup/search").param("keyword", "Level"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").isNotEmpty());
    }

    @Test
    public void testBatchLookup() throws Exception {
        List<Long> asns = List.of(1L, 701L, 999999L);
        mockMvc.perform(post("/api/asn-lookup/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(asns)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    public void testMerge_AddNew() throws Exception {
        AsnEntry newEntry = AsnEntry.builder(10000L)
                .asn4Text("AS10000")
                .name("Test ASN")
                .countryCode("US")
                .rangeType(AsnRangeType.PUBLIC_ALLOCATED)
                .productionVerified(false)
                .aliases(Collections.emptySet())
                .upstreamRelations(Collections.emptySet())
                .build();

        mockMvc.perform(post("/api/asn-lookup/merge")
                        .param("failOnConflict", "true")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(newEntry))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.addedCount").value(1));
    }

    @Test
    public void testMerge_FailOnConflict() throws Exception {
        AsnEntry conflictEntry = AsnEntry.builder(1L)
                .asn4Text("AS1-CONFLICT")
                .name("Conflict Name")
                .build();

        mockMvc.perform(post("/api/asn-lookup/merge")
                        .param("failOnConflict", "true")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(conflictEntry))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.conflictCount").value(1));
    }

    @Test
    public void testMerge_InvalidAsnRangeConflict() throws Exception {
        AsnEntry invalidEntry = AsnEntry.builder(4294967295L)
                .asn4Text("AS-RESERVED")
                .name("Reserved ASN")
                .rangeType(AsnRangeType.PUBLIC_ALLOCATED)
                .build();

        mockMvc.perform(post("/api/asn-lookup/merge")
                        .param("failOnConflict", "true")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(List.of(invalidEntry))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.conflicts[0].conflictType").value("INVALID_ASN_RANGE"));
    }

    @Test
    public void testExport() throws Exception {
        mockMvc.perform(get("/api/asn-lookup/export")
                        .param("limit", "2")
                        .param("offset", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isTruncated").value(true))
                .andExpect(jsonPath("$.entries").isArray());
    }

    @Test
    public void testGetVersion() throws Exception {
        mockMvc.perform(get("/api/asn-lookup/version"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").exists());
    }

    @Test
    public void testValidateAsn() throws Exception {
        mockMvc.perform(get("/api/asn-lookup/validate/64512"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.asn").value(64512))
                .andExpect(jsonPath("$.rangeType").value("PRIVATE_USE"))
                .andExpect(jsonPath("$.isPrivateUse").value(true));
    }

    @Test
    public void testGetByRangeType() throws Exception {
        mockMvc.perform(get("/api/asn-lookup/range-type/PRIVATE_USE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    public void testGetByCountry() throws Exception {
        mockMvc.perform(get("/api/asn-lookup/country/US"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
