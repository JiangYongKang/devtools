package com.devtools.ipv6addr;

public class Ipv6ParseException extends RuntimeException {

    public enum ErrorCode {
        NULL_INPUT,
        EMPTY_ADDRESS,
        INVALID_FORMAT,
        TOO_MANY_GROUPS,
        TOO_FEW_GROUPS,
        INVALID_GROUP_VALUE,
        LEADING_ZEROS_NOT_ALLOWED,
        AMBIGUOUS_DOUBLE_COLON,
        MULTIPLE_DOUBLE_COLONS,
        INVALID_PREFIX,
        HOST_BITS_NON_ZERO,
        BATCH_TOO_LARGE,
        ENUMERATE_TOO_LARGE,
        TOTAL_OVERFLOW,
        ZONE_ID_NOT_ALLOWED,
        IPV4_MAPPED_NOT_ALLOWED,
        LINK_LOCAL_NOT_ALLOWED,
        UNIQUE_LOCAL_NOT_ALLOWED
    }

    private final ErrorCode errorCode;
    private final String errorComponent;

    public Ipv6ParseException(ErrorCode errorCode, String message, String errorComponent) {
        super(message);
        this.errorCode = errorCode;
        this.errorComponent = errorComponent;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public String getErrorComponent() {
        return errorComponent;
    }
}
