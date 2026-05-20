package com.devtools.httpstatus.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.httpstatus.BatchResult;
import com.devtools.httpstatus.ExportResult;
import com.devtools.httpstatus.HttpStatusService;
import com.devtools.httpstatus.MergeResult;
import com.devtools.httpstatus.StatusCategory;
import com.devtools.httpstatus.StatusEntry;

class HttpStatusServiceTest {

    private HttpStatusService service;

    @BeforeEach
    void setUp() {
        service = new HttpStatusService();
    }

    @Test
    void testGetByCode_Found() {
        Optional<StatusEntry> result = service.getByCode(200);
        assertTrue(result.isPresent());
        assertEquals(200, result.get().code());
        assertEquals("OK", result.get().reasonPhrase());
    }

    @Test
    void testGetByCode_NotFound() {
        Optional<StatusEntry> result = service.getByCode(999);
        assertFalse(result.isPresent());
    }

    @Test
    void testGetByCategory() {
        List<StatusEntry> result = service.getByCategory(StatusCategory.SUCCESS);
        assertFalse(result.isEmpty());
        assertTrue(result.stream().allMatch(e -> e.category() == StatusCategory.SUCCESS));
    }

    @Test
    void testSearchByKeyword() {
        List<StatusEntry> result = service.searchByKeyword("error");
        assertFalse(result.isEmpty());
        assertTrue(result.size() <= HttpStatusService.MAX_SEARCH_RESULTS);
    }

    @Test
    void testBatchLookup_Mixed() {
        List<BatchResult> results = service.batchLookup(List.of(200, 404, 999, 500));
        assertEquals(4, results.size());
        assertTrue(results.get(0).isRegistered());
        assertTrue(results.get(1).isRegistered());
        assertFalse(results.get(2).isRegistered());
        assertEquals("UNREGISTERED", results.get(2).unregisteredMarker());
        assertTrue(results.get(3).isRegistered());
    }

    @Test
    void testRegisterCustomCodes_Success() {
        StatusEntry custom = StatusEntry.builder(599)
                .reasonPhrase("Custom Gateway Timeout Extended")
                .category(StatusCategory.CUSTOM)
                .ianaRegistered(false)
                .aliases(Collections.emptySet())
                .i18nMessages(Collections.emptyMap())
                .confidenceLevel(0.8)
                .operatorHint("Custom error for gateway timeout")
                .version(1)
                .build();

        MergeResult result = service.registerCustomCodes(List.of(custom), true);
        assertTrue(result.success());
        assertEquals(1, result.addedCount());
        assertTrue(service.getByCode(599).isPresent());
    }

    @Test
    void testRegisterCustomCodes_ConflictFailOnConflict() {
        StatusEntry custom1 = StatusEntry.builder(598)
                .reasonPhrase("First Custom")
                .category(StatusCategory.CUSTOM)
                .ianaRegistered(false)
                .version(1)
                .build();
        service.registerCustomCodes(List.of(custom1), true);

        StatusEntry custom2 = StatusEntry.builder(598)
                .reasonPhrase("Second Custom")
                .category(StatusCategory.CUSTOM)
                .ianaRegistered(false)
                .version(1)
                .build();

        MergeResult result = service.registerCustomCodes(List.of(custom2), true);
        assertFalse(result.success());
        assertEquals(1, result.conflictCount());
    }

    @Test
    void testRegisterCustomCodes_UpdateNoFailOnConflict() {
        StatusEntry custom1 = StatusEntry.builder(597)
                .reasonPhrase("First Custom")
                .category(StatusCategory.CUSTOM)
                .ianaRegistered(false)
                .version(1)
                .build();
        service.registerCustomCodes(List.of(custom1), true);

        StatusEntry custom2 = StatusEntry.builder(597)
                .reasonPhrase("Updated Custom")
                .category(StatusCategory.CUSTOM)
                .ianaRegistered(false)
                .version(1)
                .build();

        MergeResult result = service.registerCustomCodes(List.of(custom2), false);
        assertTrue(result.success());
        assertEquals(1, result.updatedCount());
    }

    @Test
    void testRegisterCustomCodes_CannotOverwriteStandard() {
        StatusEntry custom = StatusEntry.builder(200)
                .reasonPhrase("Custom OK")
                .category(StatusCategory.CUSTOM)
                .ianaRegistered(false)
                .version(1)
                .build();

        MergeResult result = service.registerCustomCodes(List.of(custom), true);
        assertFalse(result.success());
        assertEquals("CANNOT_OVERWRITE_STANDARD", result.conflicts().get(0).conflictType());
    }

    @Test
    void testExportAll_WithTruncation() {
        ExportResult result = service.exportAll(5, 0, null);
        assertNotNull(result);
        assertTrue(result.totalCount() > 0);
    }

    @Test
    void testExportAll_FilterByCategory() {
        ExportResult result = service.exportAll(100, 0, StatusCategory.CLIENT_ERROR);
        assertTrue(result.entries().stream().allMatch(e -> e.category() == StatusCategory.CLIENT_ERROR));
    }

    @Test
    void testGetCurrentVersion() {
        String version = service.getCurrentVersion();
        assertNotNull(version);
        assertTrue(version.startsWith("v1-"));
    }
}
