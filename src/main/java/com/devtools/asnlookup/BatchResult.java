package com.devtools.asnlookup;

public record BatchResult(
        int index,
        long asn,
        AsnEntry entry,
        boolean isRegistered,
        String statusMarker,
        String errorDetail
) {
    public static BatchResult registered(int index, long asn, AsnEntry entry) {
        return new BatchResult(index, asn, entry, true, "REGISTERED", null);
    }

    public static BatchResult unregistered(int index, long asn) {
        return new BatchResult(index, asn, null, false, "UNREGISTERED", null);
    }

    public static BatchResult invalid(int index, long asn, String errorDetail) {
        return new BatchResult(index, asn, null, false, "INVALID_ASN", errorDetail);
    }
}
