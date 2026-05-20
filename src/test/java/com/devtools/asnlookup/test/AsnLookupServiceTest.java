package com.devtools.asnlookup.test;

import com.devtools.asnlookup.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class AsnLookupServiceTest {

    private AsnLookupService service;

    @BeforeEach
    public void setUp() {
        service = new AsnLookupService();
    }

    @Test
    public void testGetByAsn_Found() {
        Optional<AsnEntry> result = service.getByAsn(1L);
        assertTrue(result.isPresent());
        assertEquals("Level 3 Communications", result.get().name());
    }

    @Test
    public void testGetByAsn_NotFound() {
        Optional<AsnEntry> result = service.getByAsn(999999L);
        assertFalse(result.isPresent());
    }

    @Test
    public void testValidateAsnRange_PublicAllocated() {
        AsnRangeType result = service.validateAsnRange(1234L);
        assertEquals(AsnRangeType.PUBLIC_ALLOCATED, result);
    }

    @Test
    public void testValidateAsnRange_PrivateUse() {
        AsnRangeType result = service.validateAsnRange(64512L);
        assertEquals(AsnRangeType.PRIVATE_USE, result);
    }

    @Test
    public void testValidateAsnRange_PrivateUse32Bit() {
        AsnRangeType result = service.validateAsnRange(4200000000L);
        assertEquals(AsnRangeType.PRIVATE_USE, result);
    }

    @Test
    public void testValidateAsnRange_Documentation() {
        AsnRangeType result = service.validateAsnRange(65536L);
        assertEquals(AsnRangeType.DOCUMENTATION, result);
    }

    @Test
    public void testValidateAsnRange_Reserved() {
        AsnRangeType result = service.validateAsnRange(0L);
        assertEquals(AsnRangeType.RESERVED, result);
    }

    @Test
    public void testSearchByKeyword() {
        List<AsnEntry> results = service.searchByKeyword("Level");
        assertFalse(results.isEmpty());
        assertTrue(results.stream().anyMatch(e -> e.name().contains("Level")));
    }

    @Test
    public void testBatchLookup_Mixed() {
        List<BatchResult> results = service.batchLookup(List.of(1L, 701L, 999999L, 4294967295L));
        assertEquals(4, results.size());
        assertTrue(results.getFirst().isRegistered());
        assertTrue(results.get(1).isRegistered());
        assertFalse(results.get(2).isRegistered());
        assertEquals("INVALID_ASN", results.get(3).statusMarker());
    }

    @Test
    public void testMergeAsns_AddNew() {
        AsnEntry newEntry = AsnEntry.builder(10000L)
                .asn4Text("AS10000")
                .name("Test ASN")
                .countryCode("US")
                .rangeType(AsnRangeType.PUBLIC_ALLOCATED)
                .productionVerified(false)
                .aliases(Collections.emptySet())
                .upstreamRelations(Collections.emptySet())
                .build();

        MergeResult result = service.mergeAsns(List.of(newEntry), true);
        assertTrue(result.success());
        assertEquals(1, result.addedCount());
        assertEquals(0, result.updatedCount());
        assertEquals(0, result.conflictCount());
    }

    @Test
    public void testMergeAsns_UpdateExisting() {
        AsnEntry updatedEntry = AsnEntry.builder(1L)
                .asn4Text("AS1-UPDATED")
                .name("Updated Name")
                .countryCode("US")
                .rangeType(AsnRangeType.PUBLIC_ALLOCATED)
                .productionVerified(true)
                .aliases(Collections.emptySet())
                .upstreamRelations(Collections.emptySet())
                .build();

        MergeResult result = service.mergeAsns(List.of(updatedEntry), false);
        assertTrue(result.success());
        assertEquals(0, result.addedCount());
        assertEquals(1, result.updatedCount());
    }

    @Test
    public void testMergeAsns_FailOnConflict() {
        AsnEntry conflictEntry = AsnEntry.builder(1L)
                .asn4Text("AS1-CONFLICT")
                .name("Conflict Name")
                .productionVerified(true)
                .build();

        MergeResult result = service.mergeAsns(List.of(conflictEntry), true);
        assertFalse(result.success());
        assertEquals(1, result.conflictCount());
        assertEquals("ASN_ALREADY_EXISTS", result.conflicts().get(0).conflictType());
    }

    @Test
    public void testMergeAsns_InvalidAsnRange() {
        AsnEntry invalidEntry = AsnEntry.builder(4294967295L)
                .asn4Text("AS-RESERVED")
                .name("Reserved ASN")
                .rangeType(AsnRangeType.PUBLIC_ALLOCATED)
                .build();

        MergeResult result = service.mergeAsns(List.of(invalidEntry), true);
        assertFalse(result.success());
        assertEquals(1, result.conflictCount());
        assertEquals("INVALID_ASN_RANGE", result.conflicts().get(0).conflictType());
    }

    @Test
    public void testMergeAsns_AliasesLimit() {
        Set<String> tooManyAliases = new java.util.HashSet<>();
        for (int i = 0; i < 20; i++) {
            tooManyAliases.add("alias-" + i);
        }
        AsnEntry entry = AsnEntry.builder(10001L)
                .asn4Text("AS10001")
                .name("Test Aliases")
                .aliases(tooManyAliases)
                .build();

        MergeResult result = service.mergeAsns(List.of(entry), true);
        assertFalse(result.success());
        assertEquals(1, result.conflictCount());
        assertEquals("ALIASES_LIMIT_EXCEEDED", result.conflicts().get(0).conflictType());
    }

    @Test
    public void testMergeAsns_PartialFailure() {
        AsnEntry validEntry = AsnEntry.builder(10002L)
                .asn4Text("AS10002")
                .name("Valid Entry")
                .rangeType(AsnRangeType.PUBLIC_ALLOCATED)
                .build();

        AsnEntry invalidEntry = AsnEntry.builder(4294967295L)
                .asn4Text("AS-INVALID")
                .name("Invalid Entry")
                .rangeType(AsnRangeType.PUBLIC_ALLOCATED)
                .build();

        MergeResult result = service.mergeAsns(List.of(validEntry, invalidEntry), false);
        assertTrue(result.success());
        assertEquals(1, result.addedCount());
        assertEquals(1, result.skippedCount());
        assertEquals(1, result.conflictCount());
    }

    @Test
    public void testExportAll_Truncated() {
        ExportResult result = service.exportAll(2, 0, null, null);
        assertTrue(result.isTruncated());
        assertEquals(2, result.entries().size());
        assertEquals("asn", result.sortKey());
    }

    @Test
    public void testExportAll_ByRangeType() {
        ExportResult result = service.exportAll(100, 0, AsnRangeType.PRIVATE_USE, null);
        assertFalse(result.entries().isEmpty());
        assertTrue(result.entries().stream().allMatch(e -> e.rangeType() == AsnRangeType.PRIVATE_USE));
    }

    @Test
    public void testGetByCountry() {
        List<AsnEntry> results = service.getByCountry("US");
        assertFalse(results.isEmpty());
        assertTrue(results.stream().allMatch(e -> "US".equals(e.countryCode())));
    }
}
