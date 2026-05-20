package com.devtools.dnsrr;

public class DnsParseException extends RuntimeException {
    private final String errorCode;
    private final Integer entryIndex;
    private final String errorComponent;

    public DnsParseException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.entryIndex = null;
        this.errorComponent = null;
    }

    public DnsParseException(String errorCode, String message, Integer entryIndex) {
        super(message);
        this.errorCode = errorCode;
        this.entryIndex = entryIndex;
        this.errorComponent = null;
    }

    public DnsParseException(String errorCode, String message, Integer entryIndex, String errorComponent) {
        super(message);
        this.errorCode = errorCode;
        this.entryIndex = entryIndex;
        this.errorComponent = errorComponent;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Integer getEntryIndex() {
        return entryIndex;
    }

    public String getErrorComponent() {
        return errorComponent;
    }
}
