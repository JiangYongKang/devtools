package com.devtools.depcmatrix;

import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class DepcMatrixService {

    public static final int MATRIX_VERSION = 1;
    public static final int MAX_RANGES_PER_COMPONENT = 50;
    public static final int MAX_INCOMPATIBLE_PAIRS = 500;
    public static final int MAX_EXPORT_ROWS = 1000;

    private static final String ERROR_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_COMPONENT_NOT_FOUND = "COMPONENT_NOT_FOUND";
    private static final String ERROR_RANGES_EXCEEDED = "RANGES_EXCEEDED";
    private static final String ERROR_PAIRS_EXCEEDED = "PAIRS_EXCEEDED";
    private static final String ERROR_EXPORT_EXCEEDED = "EXPORT_EXCEEDED";
    private static final String ERROR_VERSION_CONFLICT = "VERSION_CONFLICT";

    private final Map<String, MatrixEntry> matrixEntries;
    private final Set<IncompatiblePair> incompatiblePairs;
    private final AtomicLong matrixVersionCounter;
    private final Object writeLock;

    public DepcMatrixService() {
        this.matrixEntries = new ConcurrentHashMap<>();
        this.incompatiblePairs = ConcurrentHashMap.newKeySet();
        this.matrixVersionCounter = new AtomicLong(1);
        this.writeLock = new Object();
    }

    public int getMatrixVersion() {
        return MATRIX_VERSION;
    }

    public MatrixEntry registerEntry(String componentId, List<String> verifiedRanges,
                                     String epoch, String modifiedBy,
                                     long expectedVersion, String signature, String algorithm) {
        if (componentId == null || componentId.isEmpty()) {
            throw new DepcMatrixException(ERROR_NULL_INPUT, "componentId cannot be null or empty");
        }

        synchronized (writeLock) {
            MatrixEntry existing = matrixEntries.get(componentId);

            if (existing != null && existing.getEntryVersion() != expectedVersion) {
                throw new DepcMatrixException(ERROR_VERSION_CONFLICT,
                        "Version conflict: expected " + expectedVersion + ", actual " + existing.getEntryVersion());
            }

            if (verifiedRanges != null && verifiedRanges.size() > MAX_RANGES_PER_COMPONENT) {
                throw new DepcMatrixException(ERROR_RANGES_EXCEEDED,
                        "Ranges count exceeds maximum of " + MAX_RANGES_PER_COMPONENT);
            }

            long newVersion = existing == null ? 1 : existing.getEntryVersion() + 1;

            MatrixEntry.Builder builder = MatrixEntry.builder()
                    .componentId(componentId)
                    .verifiedRanges(verifiedRanges)
                    .epoch(epoch)
                    .entryVersion(newVersion)
                    .lastModifiedBy(modifiedBy)
                    .lastModifiedAt(System.currentTimeMillis())
                    .signature(signature)
                    .signatureAlgorithm(algorithm);

            MatrixEntry newEntry = builder.build();

            matrixEntries.put(componentId, newEntry);
            matrixVersionCounter.incrementAndGet();

            return newEntry;
        }
    }

    public void addIncompatiblePair(String componentA, String rangeA,
                                     String componentB, String rangeB,
                                     String mitigation, String cveReference) {
        if (incompatiblePairs.size() >= MAX_INCOMPATIBLE_PAIRS) {
            throw new DepcMatrixException(ERROR_PAIRS_EXCEEDED,
                    "Incompatible pairs count exceeds maximum of " + MAX_INCOMPATIBLE_PAIRS);
        }

        IncompatiblePair pair = new IncompatiblePair(componentA, rangeA, componentB, rangeB,
                mitigation, cveReference);

        synchronized (writeLock) {
            incompatiblePairs.add(pair);
            matrixVersionCounter.incrementAndGet();
        }
    }

    public QueryResult queryCompatibility(String componentId, String version) {
        if (componentId == null || componentId.isEmpty()) {
            throw new DepcMatrixException(ERROR_NULL_INPUT, "componentId cannot be null or empty");
        }

        MatrixEntry entry = matrixEntries.get(componentId);
        if (entry == null) {
            return new QueryResult(componentId, version, false, null,
                    Collections.emptyList(), Collections.emptyList(), false, null);
        }

        boolean isVerified = entry.isVersionVerified(version);

        List<IncompatiblePair> incompatibilities = new ArrayList<>();
        for (IncompatiblePair pair : incompatiblePairs) {
            if (pair.getComponentA().equals(componentId) && pair.getParsedRangeA().contains(version)) {
                incompatibilities.add(pair);
            } else if (pair.getComponentB().equals(componentId) && pair.getParsedRangeB().contains(version)) {
                incompatibilities.add(pair);
            }
        }

        boolean hasIncompatibility = !incompatibilities.isEmpty();

        return new QueryResult(
                componentId,
                version,
                true,
                entry.getEpoch(),
                entry.getVerifiedRanges(),
                incompatibilities,
                isVerified && !hasIncompatibility,
                entry.getLastModifiedBy()
        );
    }

    public BatchQueryResult batchQueryCompatibility(Map<String, String> componentVersions) {
        if (componentVersions == null || componentVersions.isEmpty()) {
            throw new DepcMatrixException(ERROR_NULL_INPUT, "componentVersions cannot be null or empty");
        }

        List<QueryResult> results = new ArrayList<>();
        List<String> incompatibilityWarnings = new ArrayList<>();

        for (Map.Entry<String, String> entry : componentVersions.entrySet()) {
            QueryResult result = queryCompatibility(entry.getKey(), entry.getValue());
            results.add(result);

            if (result.hasIncompatibility()) {
                for (IncompatiblePair pair : result.getIncompatibilities()) {
                    String otherComp = pair.getComponentA().equals(entry.getKey()) ?
                            pair.getComponentB() : pair.getComponentA();
                    if (componentVersions.containsKey(otherComp)) {
                        String otherVersion = componentVersions.get(otherComp);
                        String otherRange = pair.getComponentA().equals(entry.getKey()) ?
                                pair.getRangeB() : pair.getRangeA();
                        VersionRange range = new VersionRange(otherRange);
                        if (range.contains(otherVersion)) {
                            incompatibilityWarnings.add(
                                    String.format("Incompatible pair: %s:%s vs %s:%s - %s",
                                            entry.getKey(), entry.getValue(),
                                            otherComp, otherVersion,
                                            pair.getMitigation() != null ? pair.getMitigation() : "No mitigation")
                            );
                        }
                    }
                }
            }
        }

        boolean allCompatible = incompatibilityWarnings.isEmpty() &&
                results.stream().allMatch(r -> r.isComponentFound() && r.isVersionVerified());

        return new BatchQueryResult(results, allCompatible, incompatibilityWarnings);
    }

    public MergeResult mergeEntries(String componentId, List<String> additionalRanges,
                                    String modifiedBy, long expectedVersion) {
        if (componentId == null || componentId.isEmpty()) {
            throw new DepcMatrixException(ERROR_NULL_INPUT, "componentId cannot be null or empty");
        }

        synchronized (writeLock) {
            MatrixEntry existing = matrixEntries.get(componentId);
            if (existing == null) {
                throw new DepcMatrixException(ERROR_COMPONENT_NOT_FOUND,
                        "Component not found: " + componentId);
            }

            if (existing.getEntryVersion() != expectedVersion) {
                throw new DepcMatrixException(ERROR_VERSION_CONFLICT,
                        "Version conflict: expected " + expectedVersion + ", actual " + existing.getEntryVersion());
            }

            Set<String> mergedRanges = new LinkedHashSet<>(existing.getVerifiedRanges());
            if (additionalRanges != null) {
                mergedRanges.addAll(additionalRanges);
            }

            if (mergedRanges.size() > MAX_RANGES_PER_COMPONENT) {
                throw new DepcMatrixException(ERROR_RANGES_EXCEEDED,
                        "Ranges count exceeds maximum of " + MAX_RANGES_PER_COMPONENT);
            }

            List<String> overlapWarnings = checkRangeOverlaps(new ArrayList<>(mergedRanges));

            MatrixEntry newEntry = MatrixEntry.builder()
                    .componentId(componentId)
                    .verifiedRanges(new ArrayList<>(mergedRanges))
                    .epoch(existing.getEpoch())
                    .entryVersion(existing.getEntryVersion() + 1)
                    .lastModifiedBy(modifiedBy)
                    .lastModifiedAt(System.currentTimeMillis())
                    .signature(existing.getSignature())
                    .signatureAlgorithm(existing.getSignatureAlgorithm())
                    .build();

            matrixEntries.put(componentId, newEntry);
            matrixVersionCounter.incrementAndGet();

            return new MergeResult(newEntry, overlapWarnings);
        }
    }

    private List<String> checkRangeOverlaps(List<String> ranges) {
        List<String> warnings = new ArrayList<>();
        List<VersionRange> parsedRanges = new ArrayList<>();

        for (String range : ranges) {
            try {
                parsedRanges.add(new VersionRange(range));
            } catch (DepcMatrixException e) {
            }
        }

        for (int i = 0; i < parsedRanges.size(); i++) {
            for (int j = i + 1; j < parsedRanges.size(); j++) {
                VersionRange r1 = parsedRanges.get(i);
                VersionRange r2 = parsedRanges.get(j);
                if (r1.overlaps(r2)) {
                    warnings.add(String.format("Overlapping ranges: %s and %s - marking as low confidence",
                            ranges.get(i), ranges.get(j)));
                }
            }
        }

        return warnings;
    }

    public ExportResult exportMatrix(int maxRows, String format) {
        List<MatrixEntry> entries = new ArrayList<>(matrixEntries.values());
        entries.sort(Comparator.comparing(MatrixEntry::getComponentId));

        boolean truncated = false;
        List<MatrixEntry> exportedEntries;
        if (entries.size() > maxRows) {
            exportedEntries = entries.subList(0, maxRows);
            truncated = true;
        } else {
            exportedEntries = entries;
        }

        if (truncated && maxRows > MAX_EXPORT_ROWS) {
            throw new DepcMatrixException(ERROR_EXPORT_EXCEEDED,
                    "Export rows exceeds maximum of " + MAX_EXPORT_ROWS);
        }

        List<ExportRow> rows = new ArrayList<>();
        for (MatrixEntry entry : exportedEntries) {
            for (String range : entry.getVerifiedRanges()) {
                rows.add(new ExportRow(
                        entry.getComponentId(),
                        range,
                        entry.getEpoch(),
                        entry.getEntryVersion(),
                        entry.getLastModifiedBy(),
                        entry.getLastModifiedAt()
                ));
            }
        }

        rows.sort(Comparator.comparing(ExportRow::componentId)
                .thenComparing(ExportRow::verifiedRange));

        return new ExportResult(
                MATRIX_VERSION,
                matrixVersionCounter.get(),
                rows,
                incompatiblePairs.size(),
                truncated,
                "SHA-256"
        );
    }

    public MatrixEntry getEntry(String componentId) {
        return matrixEntries.get(componentId);
    }

    public Set<IncompatiblePair> getIncompatiblePairs() {
        return Collections.unmodifiableSet(incompatiblePairs);
    }

    public long getCurrentMatrixVersion() {
        return matrixVersionCounter.get();
    }

    public void clear() {
        synchronized (writeLock) {
            matrixEntries.clear();
            incompatiblePairs.clear();
            matrixVersionCounter.set(1);
        }
    }

    public static class QueryResult {
        private final String componentId;
        private final String version;
        private final boolean componentFound;
        private final String epoch;
        private final List<String> verifiedRanges;
        private final List<IncompatiblePair> incompatibilities;
        private final boolean versionVerified;
        private final String lastModifiedBy;

        public QueryResult(String componentId, String version, boolean componentFound,
                           String epoch, List<String> verifiedRanges,
                           List<IncompatiblePair> incompatibilities,
                           boolean versionVerified, String lastModifiedBy) {
            this.componentId = componentId;
            this.version = version;
            this.componentFound = componentFound;
            this.epoch = epoch;
            this.verifiedRanges = verifiedRanges;
            this.incompatibilities = incompatibilities;
            this.versionVerified = versionVerified;
            this.lastModifiedBy = lastModifiedBy;
        }

        public String getComponentId() { return componentId; }
        public String getVersion() { return version; }
        public boolean isComponentFound() { return componentFound; }
        public String getEpoch() { return epoch; }
        public List<String> getVerifiedRanges() { return verifiedRanges; }
        public List<IncompatiblePair> getIncompatibilities() { return incompatibilities; }
        public boolean isVersionVerified() { return versionVerified; }
        public boolean hasIncompatibility() { return !incompatibilities.isEmpty(); }
        public String getLastModifiedBy() { return lastModifiedBy; }
    }

    public static class BatchQueryResult {
        private final List<QueryResult> results;
        private final boolean allCompatible;
        private final List<String> incompatibilityWarnings;

        public BatchQueryResult(List<QueryResult> results, boolean allCompatible,
                                List<String> incompatibilityWarnings) {
            this.results = results;
            this.allCompatible = allCompatible;
            this.incompatibilityWarnings = incompatibilityWarnings;
        }

        public List<QueryResult> getResults() { return results; }
        public boolean isAllCompatible() { return allCompatible; }
        public List<String> getIncompatibilityWarnings() { return incompatibilityWarnings; }
    }

    public static class MergeResult {
        private final MatrixEntry mergedEntry;
        private final List<String> overlapWarnings;

        public MergeResult(MatrixEntry mergedEntry, List<String> overlapWarnings) {
            this.mergedEntry = mergedEntry;
            this.overlapWarnings = overlapWarnings;
        }

        public MatrixEntry getMergedEntry() { return mergedEntry; }
        public List<String> getOverlapWarnings() { return overlapWarnings; }
    }

    public static class ExportResult {
        private final int matrixVersion;
        private final long revision;
        private final List<ExportRow> rows;
        private final int incompatiblePairCount;
        private final boolean truncated;
        private final String signatureAlgorithm;

        public ExportResult(int matrixVersion, long revision, List<ExportRow> rows,
                            int incompatiblePairCount, boolean truncated, String signatureAlgorithm) {
            this.matrixVersion = matrixVersion;
            this.revision = revision;
            this.rows = rows;
            this.incompatiblePairCount = incompatiblePairCount;
            this.truncated = truncated;
            this.signatureAlgorithm = signatureAlgorithm;
        }

        public int getMatrixVersion() { return matrixVersion; }
        public long getRevision() { return revision; }
        public List<ExportRow> getRows() { return rows; }
        public int getIncompatiblePairCount() { return incompatiblePairCount; }
        public boolean isTruncated() { return truncated; }
        public String getSignatureAlgorithm() { return signatureAlgorithm; }
    }

    public record ExportRow(
            String componentId,
            String verifiedRange,
            String epoch,
            long entryVersion,
            String lastModifiedBy,
            long lastModifiedAt
    ) {}
}
