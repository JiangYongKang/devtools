package com.devtools.tlsfp;

import java.util.ArrayList;
import java.util.List;

public class FingerprintMatcher {
    private static final double APPROXIMATE_THRESHOLD = 0.8;

    public BatchMatchResult batchMatch(
        List<FingerprintNormalizer.NormalizedFingerprint> fingerprints,
        FingerprintLibrary.LibrarySnapshot snapshot
    ) {
        if (snapshot == null || snapshot.entries() == null || snapshot.entries().isEmpty()) {
            List<MatchResultItem> emptyResults = new ArrayList<>();
            for (int i = 0; i < fingerprints.size(); i++) {
                emptyResults.add(new MatchResultItem(
                    i,
                    fingerprints.get(i).fingerprintKey(),
                    MatchStatus.EMPTY_LIBRARY,
                    null,
                    0.0
                ));
            }
            return new BatchMatchResult(
                snapshot.versionStamp(),
                0,
                0,
                fingerprints.size(),
                emptyResults,
                true
            );
        }

        List<MatchResultItem> results = new ArrayList<>();
        int hitCount = 0;
        int approximateCount = 0;
        int missCount = 0;

        for (int i = 0; i < fingerprints.size(); i++) {
            FingerprintNormalizer.NormalizedFingerprint fp = fingerprints.get(i);
            FingerprintLibrary.FingerprintEntry entry = snapshot.entries().get(fp.fingerprintKey());

            if (entry != null) {
                results.add(new MatchResultItem(
                    i,
                    fp.fingerprintKey(),
                    MatchStatus.HIT,
                    entry,
                    1.0
                ));
                hitCount++;
            } else {
                double bestSimilarity = findBestSimilarity(fp, snapshot);
                if (bestSimilarity >= APPROXIMATE_THRESHOLD) {
                    FingerprintLibrary.FingerprintEntry approximateEntry = findBestEntry(fp, snapshot);
                    results.add(new MatchResultItem(
                        i,
                        fp.fingerprintKey(),
                        MatchStatus.APPROXIMATE_HIT,
                        approximateEntry,
                        bestSimilarity
                    ));
                    approximateCount++;
                } else {
                    results.add(new MatchResultItem(
                        i,
                        fp.fingerprintKey(),
                        MatchStatus.MISS,
                        null,
                        bestSimilarity
                    ));
                    missCount++;
                }
            }
        }

        return new BatchMatchResult(
            snapshot.versionStamp(),
            hitCount,
            approximateCount,
            missCount,
            results,
            false
        );
    }

    private double findBestSimilarity(
        FingerprintNormalizer.NormalizedFingerprint fp,
        FingerprintLibrary.LibrarySnapshot snapshot
    ) {
        double maxSimilarity = 0.0;
        for (FingerprintLibrary.FingerprintEntry entry : snapshot.entries().values()) {
            double similarity = calculateSimilarity(fp, entry.fingerprintKey());
            if (similarity > maxSimilarity) {
                maxSimilarity = similarity;
            }
        }
        return maxSimilarity;
    }

    private FingerprintLibrary.FingerprintEntry findBestEntry(
        FingerprintNormalizer.NormalizedFingerprint fp,
        FingerprintLibrary.LibrarySnapshot snapshot
    ) {
        double maxSimilarity = 0.0;
        FingerprintLibrary.FingerprintEntry bestEntry = null;
        for (FingerprintLibrary.FingerprintEntry entry : snapshot.entries().values()) {
            double similarity = calculateSimilarity(fp, entry.fingerprintKey());
            if (similarity > maxSimilarity) {
                maxSimilarity = similarity;
                bestEntry = entry;
            }
        }
        return bestEntry;
    }

    private double calculateSimilarity(
        FingerprintNormalizer.NormalizedFingerprint fp,
        String storedKey
    ) {
        String queryKey = fp.fingerprintKey();
        int matches = 0;
        int length = Math.min(queryKey.length(), storedKey.length());
        for (int i = 0; i < length; i++) {
            if (queryKey.charAt(i) == storedKey.charAt(i)) {
                matches++;
            }
        }
        return (double) matches / TlsFingerprintPolicy.HASH_TRUNCATE_LENGTH;
    }

    public enum MatchStatus {
        HIT,
        APPROXIMATE_HIT,
        MISS,
        EMPTY_LIBRARY
    }

    public record BatchMatchResult(
        long libraryVersion,
        int hitCount,
        int approximateHitCount,
        int missCount,
        List<MatchResultItem> results,
        boolean isEmptyLibrary
    ) {}

    public record MatchResultItem(
        int index,
        String queryFingerprintKey,
        MatchStatus status,
        FingerprintLibrary.FingerprintEntry matchedEntry,
        double similarity
    ) {}
}
