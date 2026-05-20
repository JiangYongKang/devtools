package com.devtools.httpstatus;

public record BatchResult(
        int index,
        int code,
        StatusEntry entry,
        boolean isRegistered,
        String unregisteredMarker
) {
    public static BatchResult registered(int index, int code, StatusEntry entry) {
        return new BatchResult(index, code, entry, true, null);
    }

    public static BatchResult unregistered(int index, int code) {
        return new BatchResult(index, code, null, false, "UNREGISTERED");
    }
}
