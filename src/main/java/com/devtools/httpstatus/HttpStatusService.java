package com.devtools.httpstatus;

import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

@Service
public class HttpStatusService {

    public static final int MAX_CUSTOM_CODES = 128;
    public static final int MAX_ALIASES_PER_CODE = 8;
    public static final int MAX_SEARCH_RESULTS = 64;
    public static final int MAX_IMPORT_ROWS = 256;
    public static final int MAX_EXPORT_ROWS = 512;
    public static final int MIN_VALID_CODE = 100;
    public static final int MAX_VALID_CODE = 599;

    private final AtomicReference<RegistrySnapshot> registry;

    public HttpStatusService() {
        this.registry = new AtomicReference<>(createDefaultSnapshot());
    }

    private RegistrySnapshot createDefaultSnapshot() {
        Map<Integer, StatusEntry> statusByCode = new HashMap<>();
        Map<String, Set<Integer>> codeByKeyword = new HashMap<>();
        Map<StatusCategory, Set<Integer>> codeByCategory = new EnumMap<>(StatusCategory.class);

        for (StatusCategory cat : StatusCategory.values()) {
            codeByCategory.put(cat, new HashSet<>());
        }

        addStandardCodes(statusByCode, codeByKeyword, codeByCategory);

        Set<String> allKeywords = codeByKeyword.keySet();
        return new RegistrySnapshot("v1-" + System.currentTimeMillis(), statusByCode, codeByKeyword, codeByCategory, allKeywords);
    }

    private void addStandardCodes(Map<Integer, StatusEntry> statusByCode, Map<String, Set<Integer>> codeByKeyword, Map<StatusCategory, Set<Integer>> codeByCategory) {
        addCode(statusByCode, codeByKeyword, codeByCategory, 100, "Continue", StatusCategory.INFORMATIONAL, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 101, "Switching Protocols", StatusCategory.INFORMATIONAL, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 102, "Processing", StatusCategory.INFORMATIONAL, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 103, "Early Hints", StatusCategory.INFORMATIONAL, true);

        addCode(statusByCode, codeByKeyword, codeByCategory, 200, "OK", StatusCategory.SUCCESS, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 201, "Created", StatusCategory.SUCCESS, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 202, "Accepted", StatusCategory.SUCCESS, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 204, "No Content", StatusCategory.SUCCESS, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 206, "Partial Content", StatusCategory.SUCCESS, true);

        addCode(statusByCode, codeByKeyword, codeByCategory, 301, "Moved Permanently", StatusCategory.REDIRECTION, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 302, "Found", StatusCategory.REDIRECTION, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 304, "Not Modified", StatusCategory.REDIRECTION, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 307, "Temporary Redirect", StatusCategory.REDIRECTION, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 308, "Permanent Redirect", StatusCategory.REDIRECTION, true);

        addCode(statusByCode, codeByKeyword, codeByCategory, 400, "Bad Request", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 401, "Unauthorized", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 403, "Forbidden", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 404, "Not Found", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 405, "Method Not Allowed", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 406, "Not Acceptable", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 408, "Request Timeout", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 409, "Conflict", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 410, "Gone", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 412, "Precondition Failed", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 413, "Payload Too Large", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 414, "URI Too Long", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 415, "Unsupported Media Type", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 422, "Unprocessable Content", StatusCategory.CLIENT_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 429, "Too Many Requests", StatusCategory.CLIENT_ERROR, true);

        addCode(statusByCode, codeByKeyword, codeByCategory, 500, "Internal Server Error", StatusCategory.SERVER_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 501, "Not Implemented", StatusCategory.SERVER_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 502, "Bad Gateway", StatusCategory.SERVER_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 503, "Service Unavailable", StatusCategory.SERVER_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 504, "Gateway Timeout", StatusCategory.SERVER_ERROR, true);
        addCode(statusByCode, codeByKeyword, codeByCategory, 505, "HTTP Version Not Supported", StatusCategory.SERVER_ERROR, true);
    }

    private void addCode(Map<Integer, StatusEntry> statusByCode, Map<String, Set<Integer>> codeByKeyword, Map<StatusCategory, Set<Integer>> codeByCategory, int code, String reasonPhrase, StatusCategory category, boolean isIanaRegistered) {
        StatusEntry entry = StatusEntry.builder(code)
                .reasonPhrase(reasonPhrase)
                .category(category)
                .ianaRegistered(isIanaRegistered)
                .aliases(Collections.emptySet())
                .i18nMessages(Collections.emptyMap())
                .operatorHint(category.name())
                .version(1)
                .build();

        statusByCode.put(code, entry);
        codeByCategory.get(category).add(code);

        for (String keyword : extractKeywords(code, reasonPhrase, category)) {
            codeByKeyword.computeIfAbsent(keyword.toLowerCase(), k -> new HashSet<>()).add(code);
        }
    }

    private Set<String> extractKeywords(int code, String reasonPhrase, StatusCategory category) {
        Set<String> keywords = new HashSet<>();
        keywords.add(String.valueOf(code));
        keywords.add(category.name().toLowerCase());
        for (String word : reasonPhrase.split("[\\s\\-]+")) {
            if (word.length() >= 2) {
                keywords.add(word.toLowerCase());
            }
        }
        return keywords;
    }

    public Optional<StatusEntry> getByCode(int code) {
        return Optional.ofNullable(registry.get().statusByCode().get(code));
    }

    public List<StatusEntry> getByCategory(StatusCategory category) {
        Set<Integer> codes = registry.get().codeByCategory().get(category);
        return codes.stream().map(registry.get().statusByCode()::get).filter(Objects::nonNull).collect(Collectors.toList());
    }

    public List<StatusEntry> searchByKeyword(String keyword) {
        String lowerKeyword = keyword.toLowerCase().trim();
        Set<Integer> matchedCodes = new HashSet<>();
        RegistrySnapshot snapshot = registry.get();

        for (Map.Entry<String, Set<Integer>> entry : snapshot.codeByKeyword().entrySet()) {
            if (entry.getKey().contains(lowerKeyword) || lowerKeyword.contains(entry.getKey())) {
                matchedCodes.addAll(entry.getValue());
            }
        }

        return matchedCodes.stream().map(snapshot.statusByCode()::get).filter(Objects::nonNull).limit(MAX_SEARCH_RESULTS).collect(Collectors.toList());
    }

    public List<BatchResult> batchLookup(List<Integer> codes) {
        List<BatchResult> results = new ArrayList<>(codes.size());
        RegistrySnapshot snapshot = registry.get();

        for (int i = 0; i < codes.size(); i++) {
            int code = codes.get(i);
            StatusEntry entry = snapshot.statusByCode().get(code);
            results.add(entry != null ? BatchResult.registered(i, code, entry) : BatchResult.unregistered(i, code));
        }

        return results;
    }

    public MergeResult registerCustomCodes(List<StatusEntry> newEntries, boolean failOnConflict) {
        if (newEntries.size() > MAX_IMPORT_ROWS) {
            throw new IllegalArgumentException("Import rows exceed limit: " + MAX_IMPORT_ROWS);
        }

        RegistrySnapshot current = registry.get();
        Map<Integer, StatusEntry> newStatusByCode = new HashMap<>(current.statusByCode());
        Map<String, Set<Integer>> newCodeByKeyword = new HashMap<>(current.codeByKeyword());
        Map<StatusCategory, Set<Integer>> newCodeByCategory = new EnumMap<>(StatusCategory.class);

        for (Map.Entry<StatusCategory, Set<Integer>> entry : current.codeByCategory().entrySet()) {
            newCodeByCategory.put(entry.getKey(), new HashSet<>(entry.getValue()));
        }

        int customCount = (int) newStatusByCode.values().stream().filter(e -> e.category() == StatusCategory.CUSTOM).count();
        List<MergeResult.ConflictEntry> conflicts = new ArrayList<>();
        int addedCount = 0;
        int updatedCount = 0;

        for (StatusEntry entry : newEntries) {
            if (entry.code() < MIN_VALID_CODE || entry.code() > MAX_VALID_CODE) {
                throw new IllegalArgumentException("Invalid status code: " + entry.code());
            }

            StatusEntry existing = newStatusByCode.get(entry.code());

            if (existing != null) {
                if (existing.category() != StatusCategory.CUSTOM && entry.category() == StatusCategory.CUSTOM) {
                    conflicts.add(new MergeResult.ConflictEntry(entry.code(), existing.reasonPhrase(), entry.reasonPhrase(), "CANNOT_OVERWRITE_STANDARD"));
                    if (failOnConflict) {
                        return new MergeResult(false, current.version(), addedCount, updatedCount, conflicts.size(), conflicts);
                    }
                    continue;
                }

                if (failOnConflict) {
                    conflicts.add(new MergeResult.ConflictEntry(entry.code(), existing.reasonPhrase(), entry.reasonPhrase(), "CODE_ALREADY_EXISTS"));
                    return new MergeResult(false, current.version(), addedCount, updatedCount, conflicts.size(), conflicts);
                }

                StatusEntry updatedEntry = StatusEntry.builder(entry.code()).reasonPhrase(entry.reasonPhrase()).category(entry.category()).ianaRegistered(entry.isIanaRegistered()).aliases(entry.aliases() != null ? entry.aliases() : Collections.emptySet()).i18nMessages(entry.i18nMessages() != null ? entry.i18nMessages() : Collections.emptyMap()).grpcMappingSuggestion(entry.grpcMappingSuggestion()).businessCodeMapping(entry.businessCodeMapping()).confidenceLevel(entry.confidenceLevel()).operatorHint(entry.operatorHint()).version(existing.version() + 1).build();

                newStatusByCode.put(entry.code(), updatedEntry);
                updatedCount++;
            } else {
                if (entry.category() == StatusCategory.CUSTOM) {
                    if (customCount >= MAX_CUSTOM_CODES) {
                        throw new IllegalStateException("Custom codes limit reached: " + MAX_CUSTOM_CODES);
                    }
                    customCount++;
                }

                newStatusByCode.put(entry.code(), entry);
                newCodeByCategory.computeIfAbsent(entry.category(), k -> new HashSet<>()).add(entry.code());

                for (String keyword : extractKeywords(entry.code(), entry.reasonPhrase(), entry.category())) {
                    newCodeByKeyword.computeIfAbsent(keyword.toLowerCase(), k -> new HashSet<>()).add(entry.code());
                }

                addedCount++;
            }
        }

        String newVersion = "v" + (Long.parseLong(current.version().split("-")[1].substring(1)) + 1) + "-" + System.currentTimeMillis();
        RegistrySnapshot newSnapshot = new RegistrySnapshot(newVersion, Collections.unmodifiableMap(newStatusByCode), Collections.unmodifiableMap(newCodeByKeyword), Collections.unmodifiableMap(newCodeByCategory), Collections.unmodifiableSet(newCodeByKeyword.keySet()));
        registry.set(newSnapshot);

        return new MergeResult(true, newVersion, addedCount, updatedCount, conflicts.size(), conflicts);
    }

    public ExportResult exportAll(int limit, int offset, StatusCategory filterCategory) {
        RegistrySnapshot snapshot = registry.get();
        List<StatusEntry> allEntries = snapshot.statusByCode().values().stream().filter(e -> filterCategory == null || e.category() == filterCategory).sorted(Comparator.comparingInt(StatusEntry::code)).collect(Collectors.toList());

        int end = Math.min(offset + limit, allEntries.size());
        boolean isTruncated = end < allEntries.size() || allEntries.size() > MAX_EXPORT_ROWS;
        int actualEnd = Math.min(end, offset + MAX_EXPORT_ROWS);

        return new ExportResult(allEntries.subList(offset, actualEnd), isTruncated, allEntries.size(), snapshot.version());
    }

    public String getCurrentVersion() {
        return registry.get().version();
    }
}
