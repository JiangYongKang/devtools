package com.devtools.tlsfp.test;

import com.devtools.tlsfp.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

public class FingerprintMatcherTest {

    @Test
    public void testMatchHit() {
        FingerprintLibrary library = new FingerprintLibrary();
        String testKey = "abcdef1234567890";
        library.importEntries(List.of(
            new FingerprintLibrary.FingerprintEntry(
                testKey,
                TlsFingerprintPolicy.POLICY_VERSION,
                "Test Browser",
                "browser",
                System.currentTimeMillis()
            )
        ));

        FingerprintMatcher matcher = new FingerprintMatcher();
        List<FingerprintNormalizer.NormalizedFingerprint> fingerprints = List.of(
            createTestFingerprint(testKey)
        );

        FingerprintMatcher.BatchMatchResult result = matcher.batchMatch(
            fingerprints,
            library.getSnapshot()
        );

        assertEquals(1, result.hitCount());
        assertEquals(0, result.approximateHitCount());
        assertEquals(0, result.missCount());
        assertFalse(result.isEmptyLibrary());
    }

    @Test
    public void testMatchMiss() {
        FingerprintLibrary library = new FingerprintLibrary();
        library.importEntries(List.of(
            new FingerprintLibrary.FingerprintEntry(
                "abcdef1234567890",
                TlsFingerprintPolicy.POLICY_VERSION,
                "Test Browser",
                "browser",
                System.currentTimeMillis()
            )
        ));

        FingerprintMatcher matcher = new FingerprintMatcher();
        List<FingerprintNormalizer.NormalizedFingerprint> fingerprints = List.of(
            createTestFingerprint("0000000000000000")
        );

        FingerprintMatcher.BatchMatchResult result = matcher.batchMatch(
            fingerprints,
            library.getSnapshot()
        );

        assertEquals(0, result.hitCount());
        assertEquals(1, result.missCount());
    }

    @Test
    public void testEmptyLibraryMatch() {
        FingerprintLibrary library = new FingerprintLibrary();
        FingerprintMatcher matcher = new FingerprintMatcher();
        List<FingerprintNormalizer.NormalizedFingerprint> fingerprints = List.of(
            createTestFingerprint("abcdef1234567890")
        );

        FingerprintMatcher.BatchMatchResult result = matcher.batchMatch(
            fingerprints,
            library.getSnapshot()
        );

        assertTrue(result.isEmptyLibrary());
        assertEquals(FingerprintMatcher.MatchStatus.EMPTY_LIBRARY, result.results().get(0).status());
    }

    @Test
    public void testBatchSizeExceeded() {
        TlsFingerprintService service = new TlsFingerprintService();
        List<ClientHelloFields> largeList = new java.util.ArrayList<>();
        for (int i = 0; i < TlsFingerprintPolicy.MAX_BATCH_ENTRIES + 1; i++) {
            largeList.add(new ClientHelloFields(
                "TLSv1.2",
                List.of(0x000A),
                List.of(0),
                null,
                null,
                null,
                null
            ));
        }

        assertThrows(TlsFingerprintService.BatchSizeExceededException.class, () -> {
            service.generateBatchFingerprints(largeList);
        });
    }

    private FingerprintNormalizer.NormalizedFingerprint createTestFingerprint(String key) {
        return new FingerprintNormalizer.NormalizedFingerprint(
            TlsFingerprintPolicy.POLICY_VERSION,
            key,
            key + key,
            "TLSv1.2",
            List.of(0x000A),
            List.of(0),
            "abc123",
            "",
            "",
            false
        );
    }
}
