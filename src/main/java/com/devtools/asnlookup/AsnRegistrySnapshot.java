package com.devtools.asnlookup;

import java.util.Map;
import java.util.Set;

public record AsnRegistrySnapshot(
        String version,
        Map<Long, AsnEntry> asnByNumber,
        Map<String, Set<Long>> asnByKeyword,
        Map<AsnRangeType, Set<Long>> asnByRangeType,
        Map<String, Set<Long>> asnByCountry,
        Set<String> allKeywords
) {
}
