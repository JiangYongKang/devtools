package com.devtools.macaddr;

public class MacAddressResult {
    private final boolean success;
    private final String originalInput;
    private final String normalizedMac;
    private final String ouiPrefix;
    private final boolean multicast;
    private final boolean localAdmin;
    private final boolean broadcast;
    private final boolean allZero;
    private final byte[] rawBytes;
    private final String vendorName;
    private final boolean ouiFound;
    private final MacAddressErrorCode errorCode;
    private final String errorMessage;
    private final boolean tableVersionMatch;

    private MacAddressResult(Builder builder) {
        this.success = builder.success;
        this.originalInput = builder.originalInput;
        this.normalizedMac = builder.normalizedMac;
        this.ouiPrefix = builder.ouiPrefix;
        this.multicast = builder.multicast;
        this.localAdmin = builder.localAdmin;
        this.broadcast = builder.broadcast;
        this.allZero = builder.allZero;
        this.rawBytes = builder.rawBytes;
        this.vendorName = builder.vendorName;
        this.ouiFound = builder.ouiFound;
        this.errorCode = builder.errorCode;
        this.errorMessage = builder.errorMessage;
        this.tableVersionMatch = builder.tableVersionMatch;
    }

    public static MacAddressResult success(String original, String normalized, String oui, boolean mc, boolean la, boolean bc, boolean az, byte[] bytes) {
        return new Builder()
                .success(true)
                .originalInput(original)
                .normalizedMac(normalized)
                .ouiPrefix(oui)
                .multicast(mc)
                .localAdmin(la)
                .broadcast(bc)
                .allZero(az)
                .rawBytes(bytes)
                .tableVersionMatch(true)
                .build();
    }

    public static MacAddressResult failure(String original, MacAddressErrorCode code, String message) {
        return new Builder()
                .success(false)
                .originalInput(original)
                .errorCode(code)
                .errorMessage(message)
                .build();
    }

    public MacAddressResult withVendor(String vendor, boolean found) {
        return new Builder(this)
                .vendorName(vendor)
                .ouiFound(found)
                .build();
    }

    public MacAddressResult withTableVersionMismatch() {
        return new Builder(this)
                .tableVersionMatch(false)
                .build();
    }

    public static class Builder {
        private boolean success;
        private String originalInput;
        private String normalizedMac;
        private String ouiPrefix;
        private boolean multicast;
        private boolean localAdmin;
        private boolean broadcast;
        private boolean allZero;
        private byte[] rawBytes;
        private String vendorName;
        private boolean ouiFound;
        private MacAddressErrorCode errorCode;
        private String errorMessage;
        private boolean tableVersionMatch;

        public Builder() {}

        public Builder(MacAddressResult other) {
            this.success = other.success;
            this.originalInput = other.originalInput;
            this.normalizedMac = other.normalizedMac;
            this.ouiPrefix = other.ouiPrefix;
            this.multicast = other.multicast;
            this.localAdmin = other.localAdmin;
            this.broadcast = other.broadcast;
            this.allZero = other.allZero;
            this.rawBytes = other.rawBytes;
            this.vendorName = other.vendorName;
            this.ouiFound = other.ouiFound;
            this.errorCode = other.errorCode;
            this.errorMessage = other.errorMessage;
            this.tableVersionMatch = other.tableVersionMatch;
        }

        public Builder success(boolean value) { success = value; return this; }
        public Builder originalInput(String value) { originalInput = value; return this; }
        public Builder normalizedMac(String value) { normalizedMac = value; return this; }
        public Builder ouiPrefix(String value) { ouiPrefix = value; return this; }
        public Builder multicast(boolean value) { multicast = value; return this; }
        public Builder localAdmin(boolean value) { localAdmin = value; return this; }
        public Builder broadcast(boolean value) { broadcast = value; return this; }
        public Builder allZero(boolean value) { allZero = value; return this; }
        public Builder rawBytes(byte[] value) { rawBytes = value; return this; }
        public Builder vendorName(String value) { vendorName = value; return this; }
        public Builder ouiFound(boolean value) { ouiFound = value; return this; }
        public Builder errorCode(MacAddressErrorCode value) { errorCode = value; return this; }
        public Builder errorMessage(String value) { errorMessage = value; return this; }
        public Builder tableVersionMatch(boolean value) { tableVersionMatch = value; return this; }

        public MacAddressResult build() { return new MacAddressResult(this); }
    }

    public boolean isSuccess() { return success; }
    public String getOriginalInput() { return originalInput; }
    public String getNormalizedMac() { return normalizedMac; }
    public String getOuiPrefix() { return ouiPrefix; }
    public boolean isMulticast() { return multicast; }
    public boolean isLocalAdmin() { return localAdmin; }
    public boolean isBroadcast() { return broadcast; }
    public boolean isAllZero() { return allZero; }
    public byte[] getRawBytes() { return rawBytes; }
    public String getVendorName() { return vendorName; }
    public boolean isOuiFound() { return ouiFound; }
    public MacAddressErrorCode getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
    public boolean isTableVersionMatch() { return tableVersionMatch; }
}
