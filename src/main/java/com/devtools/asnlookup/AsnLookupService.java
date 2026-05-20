package com.devtools.asnlookup;

import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

@Service
public class AsnLookupService {

    public static final int MAX_ENTRIES = 10000;
    public static final int MAX_ALIASES_PER_ASN = 16;
    public static final int MAX_RELATIONS_PER_ASN = 32;
    public static final int MAX_SEARCH_RESULTS = 128;
    public static final int MAX_IMPORT_ROWS = 512;
    public static final int MAX_EXPORT_ROWS = 1024;
    public static final long MIN_16BIT_ASN = 1L;
    public static final long MAX_16BIT_ASN = 65535L;
    public static final long MIN_32BIT_ASN = 65536L;
    public static final long MAX_32BIT_ASN = 4294967295L;

    public static final long RESERVED_START_1 = 0L;
    public static final long RESERVED_END_1 = 0L;
    public static final long PRIVATE_START = 64512L;
    public static final long PRIVATE_END = 65534L;
    public static final long RESERVED_START_2 = 65535L;
    public static final long RESERVED_END_2 = 65535L;
    public static final long DOC_START = 65536L;
    public static final long DOC_END = 65551L;
    public static final long PRIVATE_32BIT_START = 4200000000L;
    public static final long PRIVATE_32BIT_END = 4294967294L;
    public static final long RESERVED_LAST = 4294967295L;

    private final AtomicReference<AsnRegistrySnapshot> registry;

    public AsnLookupService() {
        this.registry = new AtomicReference<>(createDefaultSnapshot());
    }

    private AsnRegistrySnapshot createDefaultSnapshot() {
        Map<Long, AsnEntry> asnByNumber = new HashMap<>();
        Map<String, Set<Long>> asnByKeyword = new HashMap<>();
        Map<AsnRangeType, Set<Long>> asnByRangeType = new EnumMap<>(AsnRangeType.class);
        Map<String, Set<Long>> asnByCountry = new HashMap<>();

        for (AsnRangeType type : AsnRangeType.values()) {
            asnByRangeType.put(type, new HashSet<>());
        }

        addWellKnownAsns(asnByNumber, asnByKeyword, asnByRangeType, asnByCountry);

        Set<String> allKeywords = asnByKeyword.keySet();
        return new AsnRegistrySnapshot("v1-" + System.currentTimeMillis(), asnByNumber, asnByKeyword, asnByRangeType, asnByCountry, allKeywords);
    }

    private void addWellKnownAsns(Map<Long, AsnEntry> asnByNumber, Map<String, Set<Long>> asnByKeyword, Map<AsnRangeType, Set<Long>> asnByRangeType, Map<String, Set<Long>> asnByCountry) {
        addAsn(asnByNumber, asnByKeyword, asnByRangeType, asnByCountry, 1L, "AS1", "Level 3 Communications", "US", "North America", AsnRangeType.PUBLIC_ALLOCATED, true, "ARIN", "LVLT");
        addAsn(asnByNumber, asnByKeyword, asnByRangeType, asnByCountry, 701L, "AS701", "UUNET", "US", "North America", AsnRangeType.PUBLIC_ALLOCATED, true, "ARIN", "UUNET");
        addAsn(asnByNumber, asnByKeyword, asnByRangeType, asnByCountry, 1239L, "AS1239", "Sprint", "US", "North America", AsnRangeType.PUBLIC_ALLOCATED, true, "ARIN", "SPRINT");
        addAsn(asnByNumber, asnByKeyword, asnByRangeType, asnByCountry, 2914L, "AS2914", "NTT Communications", "JP", "Asia", AsnRangeType.PUBLIC_ALLOCATED, true, "APNIC", "NTT");
        addAsn(asnByNumber, asnByKeyword, asnByRangeType, asnByCountry, 3356L, "AS3356", "Level 3 Communications", "US", "North America", AsnRangeType.PUBLIC_ALLOCATED, true, "ARIN", "LVLT-3356");
        addAsn(asnByNumber, asnByKeyword, asnByRangeType, asnByCountry, 64512L, "AS64512", "Private Use ASN 1", "", "Private", AsnRangeType.PRIVATE_USE, false, "", "PRIVATE-1");
        addAsn(asnByNumber, asnByKeyword, asnByRangeType, asnByCountry, 65534L, "AS65534", "Private Use ASN Last", "", "Private", AsnRangeType.PRIVATE_USE, false, "", "PRIVATE-LAST");
    }

    private void addAsn(Map<Long, AsnEntry> asnByNumber, Map<String, Set<Long>> asnByKeyword, Map<AsnRangeType, Set<Long>> asnByRangeType, Map<String, Set<Long>> asnByCountry, long asn, String asn4Text, String name, String countryCode, String region, AsnRangeType rangeType, boolean isProductionVerified, String rirName, String operatorHint) {
        AsnEntry entry = AsnEntry.builder(asn)
                .asn4Text(asn4Text)
                .name(name)
                .countryCode(countryCode)
                .region(region)
                .rangeType(rangeType)
                .productionVerified(isProductionVerified)
                .aliases(Collections.emptySet())
                .upstreamRelations(Collections.emptySet())
                .rirName(rirName)
                .operatorHint(operatorHint)
                .version(1)
                .build();

        asnByNumber.put(asn, entry);
        asnByRangeType.get(rangeType).add(asn);
        if (!countryCode.isEmpty()) {
            asnByCountry.computeIfAbsent(countryCode, k -> new HashSet<>()).add(asn);
        }

        for (String keyword : extractKeywords(asn, asn4Text, name, countryCode, region, operatorHint)) {
            asnByKeyword.computeIfAbsent(keyword.toLowerCase(), k -> new HashSet<>()).add(asn);
        }
    }

    private Set<String> extractKeywords(long asn, String asn4Text, String name, String countryCode, String region, String operatorHint) {
        Set<String> keywords = new HashSet<>();
        keywords.add(String.valueOf(asn));
        keywords.add(asn4Text);
        if (name != null) {
            for (String word : name.split("[\\s\\-\\.]+")) {
                if (word.length() >= 2) {
                    keywords.add(word.toLowerCase());
                }
            }
        }
        if (countryCode != null && !countryCode.isEmpty()) {
            keywords.add(countryCode.toLowerCase());
        }
        if (region != null && !region.isEmpty()) {
            keywords.add(region.toLowerCase());
        }
        if (operatorHint != null && !operatorHint.isEmpty()) {
            keywords.add(operatorHint.toLowerCase());
        }
        return keywords;
    }

    public AsnRangeType validateAsnRange(long asn) {
        if (asn == RESERVED_START_1) {
            return AsnRangeType.RESERVED;
        }
        if (asn >= PRIVATE_START && asn <= PRIVATE_END) {
            return AsnRangeType.PRIVATE_USE;
        }
        if (asn == RESERVED_START_2) {
            return AsnRangeType.RESERVED;
        }
        if (asn >= DOC_START && asn <= DOC_END) {
            return AsnRangeType.DOCUMENTATION;
        }
        if (asn >= PRIVATE_32BIT_START && asn <= PRIVATE_32BIT_END) {
            return AsnRangeType.PRIVATE_USE;
        }
        if (asn == RESERVED_LAST) {
            return AsnRangeType.RESERVED;
        }
        if (asn < MIN_16BIT_ASN || asn > MAX_32BIT_ASN) {
            return AsnRangeType.RESERVED;
        }
        return AsnRangeType.PUBLIC_ALLOCATED;
    }

    public Optional<AsnEntry> getByAsn(long asn) {
        return Optional.ofNullable(registry.get().asnByNumber().get(asn));
    }

    public List<AsnEntry> getByRangeType(AsnRangeType rangeType) {
        Set<Long> asns = registry.get().asnByRangeType().get(rangeType);
        return asns.stream().map(registry.get().asnByNumber()::get).filter(Objects::nonNull).collect(Collectors.toList());
    }

    public List<AsnEntry> getByCountry(String countryCode) {
        Set<Long> asns = registry.get().asnByCountry().getOrDefault(countryCode.toUpperCase(), Collections.emptySet());
        return asns.stream().map(registry.get().asnByNumber()::get).filter(Objects::nonNull).collect(Collectors.toList());
    }

    public List<AsnEntry> searchByKeyword(String keyword) {
        String lowerKeyword = keyword.toLowerCase().trim();
        Set<Long> matchedAsns = new HashSet<>();
        AsnRegistrySnapshot snapshot = registry.get();

        for (Map.Entry<String, Set<Long>> entry : snapshot.asnByKeyword().entrySet()) {
            if (entry.getKey().contains(lowerKeyword) || lowerKeyword.contains(entry.getKey())) {
                matchedAsns.addAll(entry.getValue());
            }
        }

        return matchedAsns.stream().map(snapshot.asnByNumber()::get).filter(Objects::nonNull).limit(MAX_SEARCH_RESULTS).collect(Collectors.toList());
    }

    public List<BatchResult> batchLookup(List<Long> asns) {
        List<BatchResult> results = new ArrayList<>(asns.size());
        AsnRegistrySnapshot snapshot = registry.get();

        for (int i = 0; i < asns.size(); i++) {
            long asn = asns.get(i);
            AsnRangeType rangeType = validateAsnRange(asn);
            if (rangeType == AsnRangeType.RESERVED && asn != 0) {
                results.add(BatchResult.invalid(i, asn, "ASN out of valid range"));
                continue;
            }
            AsnEntry entry = snapshot.asnByNumber().get(asn);
            results.add(entry != null ? BatchResult.registered(i, asn, entry) : BatchResult.unregistered(i, asn));
        }

        return results;
    }

    public MergeResult mergeAsns(List<AsnEntry> newEntries, boolean failOnConflict) {
        if (newEntries.size() > MAX_IMPORT_ROWS) {
            throw new IllegalArgumentException("Import rows exceed limit: " + MAX_IMPORT_ROWS);
        }

        AsnRegistrySnapshot current = registry.get();
        Map<Long, AsnEntry> newAsnByNumber = new HashMap<>(current.asnByNumber());
        Map<String, Set<Long>> newAsnByKeyword = new HashMap<>(current.asnByKeyword());
        Map<AsnRangeType, Set<Long>> newAsnByRangeType = new EnumMap<>(AsnRangeType.class);
        Map<String, Set<Long>> newAsnByCountry = new HashMap<>(current.asnByCountry());

        for (Map.Entry<AsnRangeType, Set<Long>> entry : current.asnByRangeType().entrySet()) {
            newAsnByRangeType.put(entry.getKey(), new HashSet<>(entry.getValue()));
        }

        List<MergeResult.ConflictEntry> conflicts = new ArrayList<>();
        int addedCount = 0;
        int updatedCount = 0;
        int skippedCount = 0;

        for (AsnEntry entry : newEntries) {
            AsnRangeType rangeType = validateAsnRange(entry.asn());
            if (rangeType == AsnRangeType.RESERVED && entry.rangeType() != AsnRangeType.RESERVED) {
                conflicts.add(new MergeResult.ConflictEntry(entry.asn(), null, entry.name(), "INVALID_ASN_RANGE", "ASN falls in reserved range"));
                if (failOnConflict) {
                    return new MergeResult(false, current.version(), addedCount, updatedCount, skippedCount, conflicts.size(), conflicts);
                }
                skippedCount++;
                continue;
            }

            if (entry.aliases() != null && entry.aliases().size() > MAX_ALIASES_PER_ASN) {
                conflicts.add(new MergeResult.ConflictEntry(entry.asn(), null, entry.name(), "ALIASES_LIMIT_EXCEEDED", "Max aliases: " + MAX_ALIASES_PER_ASN));
                if (failOnConflict) {
                    return new MergeResult(false, current.version(), addedCount, updatedCount, skippedCount, conflicts.size(), conflicts);
                }
                skippedCount++;
                continue;
            }

            if (entry.upstreamRelations() != null && entry.upstreamRelations().size() > MAX_RELATIONS_PER_ASN) {
                conflicts.add(new MergeResult.ConflictEntry(entry.asn(), null, entry.name(), "RELATIONS_LIMIT_EXCEEDED", "Max relations: " + MAX_RELATIONS_PER_ASN));
                if (failOnConflict) {
                    return new MergeResult(false, current.version(), addedCount, updatedCount, skippedCount, conflicts.size(), conflicts);
                }
                skippedCount++;
                continue;
            }

            AsnEntry existing = newAsnByNumber.get(entry.asn());

            if (existing != null) {
                if (existing.isProductionVerified() && !entry.isProductionVerified()) {
                    conflicts.add(new MergeResult.ConflictEntry(entry.asn(), existing.name(), entry.name(), "CANNOT_DOWNGRADE_VERIFICATION", "Cannot overwrite verified entry with unverified"));
                    if (failOnConflict) {
                        return new MergeResult(false, current.version(), addedCount, updatedCount, skippedCount, conflicts.size(), conflicts);
                    }
                    skippedCount++;
                    continue;
                }

                if (failOnConflict) {
                    conflicts.add(new MergeResult.ConflictEntry(entry.asn(), existing.name(), entry.name(), "ASN_ALREADY_EXISTS", "ASN already registered with different entry"));
                    return new MergeResult(false, current.version(), addedCount, updatedCount, skippedCount, conflicts.size(), conflicts);
                }

                Set<String> mergedAliases = new HashSet<>(existing.aliases() != null ? existing.aliases() : Collections.emptySet());
                if (entry.aliases() != null) {
                    mergedAliases.addAll(entry.aliases());
                }
                if (mergedAliases.size() > MAX_ALIASES_PER_ASN) {
                    conflicts.add(new MergeResult.ConflictEntry(entry.asn(), existing.name(), entry.name(), "MERGED_ALIASES_LIMIT_EXCEEDED", "Max aliases after merge: " + MAX_ALIASES_PER_ASN));
                    skippedCount++;
                    continue;
                }

                Set<AsnEntry.UpstreamRelation> mergedRelations = new HashSet<>(existing.upstreamRelations() != null ? existing.upstreamRelations() : Collections.emptySet());
                if (entry.upstreamRelations() != null) {
                    mergedRelations.addAll(entry.upstreamRelations());
                }
                if (mergedRelations.size() > MAX_RELATIONS_PER_ASN) {
                    conflicts.add(new MergeResult.ConflictEntry(entry.asn(), existing.name(), entry.name(), "MERGED_RELATIONS_LIMIT_EXCEEDED", "Max relations after merge: " + MAX_RELATIONS_PER_ASN));
                    skippedCount++;
                    continue;
                }

                AsnEntry updatedEntry = AsnEntry.builder(entry.asn())
                        .asn4Text(entry.asn4Text() != null ? entry.asn4Text() : existing.asn4Text())
                        .name(entry.name() != null ? entry.name() : existing.name())
                        .countryCode(entry.countryCode() != null ? entry.countryCode() : existing.countryCode())
                        .region(entry.region() != null ? entry.region() : existing.region())
                        .rangeType(entry.rangeType() != null ? entry.rangeType() : existing.rangeType())
                        .productionVerified(entry.isProductionVerified() || existing.isProductionVerified())
                        .aliases(Collections.unmodifiableSet(mergedAliases))
                        .upstreamRelations(Collections.unmodifiableSet(mergedRelations))
                        .rirName(entry.rirName() != null ? entry.rirName() : existing.rirName())
                        .registrationDate(entry.registrationDate() != null ? entry.registrationDate() : existing.registrationDate())
                        .lastUpdated(entry.lastUpdated() != null ? entry.lastUpdated() : existing.lastUpdated())
                        .operatorHint(entry.operatorHint() != null ? entry.operatorHint() : existing.operatorHint())
                        .version(existing.version() + 1)
                        .build();

                newAsnByNumber.put(entry.asn(), updatedEntry);
                updatedCount++;
            } else {
                if (newAsnByNumber.size() >= MAX_ENTRIES) {
                    throw new IllegalStateException("ASN entries limit reached: " + MAX_ENTRIES);
                }

                newAsnByNumber.put(entry.asn(), entry);
                newAsnByRangeType.computeIfAbsent(rangeType, k -> new HashSet<>()).add(entry.asn());
                if (entry.countryCode() != null && !entry.countryCode().isEmpty()) {
                    newAsnByCountry.computeIfAbsent(entry.countryCode(), k -> new HashSet<>()).add(entry.asn());
                }

                for (String keyword : extractKeywords(entry.asn(), entry.asn4Text(), entry.name(), entry.countryCode(), entry.region(), entry.operatorHint())) {
                    newAsnByKeyword.computeIfAbsent(keyword.toLowerCase(), k -> new HashSet<>()).add(entry.asn());
                }

                addedCount++;
            }
        }

        String newVersion = "v" + (Long.parseLong(current.version().split("-")[1].substring(1)) + 1) + "-" + System.currentTimeMillis();
        AsnRegistrySnapshot newSnapshot = new AsnRegistrySnapshot(newVersion, Collections.unmodifiableMap(newAsnByNumber), Collections.unmodifiableMap(newAsnByKeyword), Collections.unmodifiableMap(newAsnByRangeType), Collections.unmodifiableMap(newAsnByCountry), Collections.unmodifiableSet(newAsnByKeyword.keySet()));
        registry.set(newSnapshot);

        return new MergeResult(true, newVersion, addedCount, updatedCount, skippedCount, conflicts.size(), conflicts);
    }

    public ExportResult exportAll(int limit, int offset, AsnRangeType filterRangeType, String filterCountry) {
        AsnRegistrySnapshot snapshot = registry.get();
        List<AsnEntry> allEntries = snapshot.asnByNumber().values().stream()
                .filter(e -> filterRangeType == null || e.rangeType() == filterRangeType)
                .filter(e -> filterCountry == null || filterCountry.isEmpty() || filterCountry.equals(e.countryCode()))
                .sorted(Comparator.comparingLong(AsnEntry::asn))
                .collect(Collectors.toList());

        int end = Math.min(offset + limit, allEntries.size());
        boolean isTruncated = end < allEntries.size() || limit > MAX_EXPORT_ROWS;
        int actualEnd = Math.min(end, offset + MAX_EXPORT_ROWS);

        return new ExportResult(allEntries.subList(offset, actualEnd), isTruncated, allEntries.size(), snapshot.version(), "asn");
    }

    public String getCurrentVersion() {
        return registry.get().version();
    }
}
