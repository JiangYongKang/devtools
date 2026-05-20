package com.devtools.httpstatus;

import java.util.Map;
import java.util.Set;

public record RegistrySnapshot(
        String version,
        Map<Integer, StatusEntry> statusByCode,
        Map<String, Set<Integer>> codeByKeyword,
        Map<StatusCategory, Set<Integer>> codeByCategory,
        Set<String> allKeywords
) {
}
