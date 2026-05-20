package com.devtools.dnsrr;

public record DnsConflict(
        String conflictType,
        int entryIndex1,
        int entryIndex2,
        String owner,
        String type1,
        String type2,
        String message
) {
}
