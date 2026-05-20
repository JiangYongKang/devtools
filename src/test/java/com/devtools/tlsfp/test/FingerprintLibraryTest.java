package com.devtools.tlsfp.test;

import com.devtools.tlsfp.FingerprintLibrary;
import com.devtools.tlsfp.TlsFingerprintPolicy;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

public class FingerprintLibraryTest {

    @Test
    public void testImportSuccess() {
        FingerprintLibrary library = new FingerprintLibrary();
        List<FingerprintLibrary.FingerprintEntry> entries = List.of(
            new FingerprintLibrary.FingerprintEntry(
                "abcdef1234567890",
                TlsFingerprintPolicy.POLICY_VERSION,
                "Chrome Browser",
                "browser",
                System.currentTimeMillis()
            )
        );

        FingerprintLibrary.ImportResult result = library.importEntries(entries);

        assertEquals(1, result.successCount());
        assertEquals(0, result.failedCount());
        assertEquals(1, result.totalEntries());
        assertEquals(1, result.versionStamp());
    }

    @Test
    public void testImportPartialFailure() {
        FingerprintLibrary library = new FingerprintLibrary();
        List<FingerprintLibrary.FingerprintEntry> entries = List.of(
            new FingerprintLibrary.FingerprintEntry(
                "abcdef1234567890",
                TlsFingerprintPolicy.POLICY_VERSION,
                "Chrome Browser",
                "browser",
                System.currentTimeMillis()
            ),
            new FingerprintLibrary.FingerprintEntry(
                "invalid",
                TlsFingerprintPolicy.POLICY_VERSION,
                "Invalid",
                "test",
                System.currentTimeMillis()
            ),
            new FingerprintLibrary.FingerprintEntry(
                "1234567890abcdef",
                TlsFingerprintPolicy.POLICY_VERSION,
                "Firefox Browser",
                "browser",
                System.currentTimeMillis()
            )
        );

        FingerprintLibrary.ImportResult result = library.importEntries(entries);

        assertEquals(2, result.successCount());
        assertEquals(1, result.failedCount());
        assertEquals(2, result.totalEntries());
        assertEquals(1, result.failedEntries().get(0).index());
    }

    @Test
    public void testPolicyVersionMismatch() {
        FingerprintLibrary library = new FingerprintLibrary();
        List<FingerprintLibrary.FingerprintEntry> entries = List.of(
            new FingerprintLibrary.FingerprintEntry(
                "abcdef1234567890",
                "INVALID_VERSION",
                "Test",
                "test",
                System.currentTimeMillis()
            )
        );

        FingerprintLibrary.ImportResult result = library.importEntries(entries);

        assertEquals(0, result.successCount());
        assertEquals(1, result.failedCount());
    }

    @Test
    public void testEmptyLibrary() {
        FingerprintLibrary library = new FingerprintLibrary();
        assertTrue(library.isEmpty());

        FingerprintLibrary.LibrarySnapshot snapshot = library.getSnapshot();
        assertEquals(0, snapshot.entryCount());
    }

    @Test
    public void testClearLibrary() {
        FingerprintLibrary library = new FingerprintLibrary();
        List<FingerprintLibrary.FingerprintEntry> entries = List.of(
            new FingerprintLibrary.FingerprintEntry(
                "abcdef1234567890",
                TlsFingerprintPolicy.POLICY_VERSION,
                "Test",
                "test",
                System.currentTimeMillis()
            )
        );
        library.importEntries(entries);
        assertFalse(library.isEmpty());

        library.clear();
        assertTrue(library.isEmpty());
        assertEquals(2, library.getSnapshot().versionStamp());
    }
}
