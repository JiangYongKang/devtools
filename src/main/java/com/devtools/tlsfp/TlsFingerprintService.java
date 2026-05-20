package com.devtools.tlsfp;

import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.List;

@Service
public class TlsFingerprintService {
    private final FingerprintNormalizer normalizer = new FingerprintNormalizer();
    private final FingerprintLibrary library = new FingerprintLibrary();
    private final FingerprintMatcher matcher = new FingerprintMatcher();

    public FingerprintNormalizer.NormalizedFingerprint generateFingerprint(ClientHelloFields fields) {
        return normalizer.normalize(fields);
    }

    public List<FingerprintNormalizer.NormalizedFingerprint> generateBatchFingerprints(
        List<ClientHelloFields> fieldsList
    ) {
        if (!TlsFingerprintPolicy.isBatchSizeValid(fieldsList.size())) {
            throw new BatchSizeExceededException(
                "批量处理数量超出限制，最大: " + TlsFingerprintPolicy.MAX_BATCH_ENTRIES
            );
        }
        List<FingerprintNormalizer.NormalizedFingerprint> results = new ArrayList<>();
        for (ClientHelloFields fields : fieldsList) {
            results.add(normalizer.normalize(fields));
        }
        return results;
    }

    public FingerprintLibrary.ImportResult importFingerprints(List<FingerprintLibrary.FingerprintEntry> entries) {
        return library.importEntries(entries);
    }

    public FingerprintMatcher.BatchMatchResult matchFingerprints(
        List<FingerprintNormalizer.NormalizedFingerprint> fingerprints
    ) {
        FingerprintLibrary.LibrarySnapshot snapshot = library.getSnapshot();
        return matcher.batchMatch(fingerprints, snapshot);
    }

    public LibraryStatus getLibraryStatus() {
        FingerprintLibrary.LibrarySnapshot snapshot = library.getSnapshot();
        return new LibraryStatus(
            snapshot.versionStamp(),
            snapshot.entryCount(),
            TlsFingerprintPolicy.POLICY_VERSION,
            library.isEmpty()
        );
    }

    public void clearLibrary() {
        library.clear();
    }

    public static class BatchSizeExceededException extends RuntimeException {
        public BatchSizeExceededException(String message) {
            super(message);
        }
    }

    public static class PolicyVersionMismatchException extends RuntimeException {
        public PolicyVersionMismatchException(String message) {
            super(message);
        }
    }

    public record LibraryStatus(
        long versionStamp,
        int entryCount,
        String policyVersion,
        boolean isEmpty
    ) {}
}
