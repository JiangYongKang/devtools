package com.devtools.uuidtool;

public record UuidSegmentedView(
        String timeLow,
        String timeMid,
        String timeHiAndVersion,
        String clockSeqHiAndReserved,
        String clockSeqLow,
        String node
) {

    public static UuidSegmentedView fromUuid(java.util.UUID uuid) {
        if (uuid == null) {
            throw new UuidException("NULL_INPUT", "UUID cannot be null");
        }
        String canonical = uuid.toString();
        String[] parts = canonical.split("-");
        return new UuidSegmentedView(parts[0], parts[1], parts[2], parts[3].substring(0, 2), parts[3].substring(2), parts[4]);
    }

    public String toCanonical() {
        return timeLow + "-" + timeMid + "-" + timeHiAndVersion + "-" + clockSeqHiAndReserved + clockSeqLow + "-" + node;
    }

    public java.util.UUID toUuid() {
        return java.util.UUID.fromString(toCanonical());
    }
}
