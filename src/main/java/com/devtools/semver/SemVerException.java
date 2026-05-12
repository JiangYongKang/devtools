package com.devtools.semver;

public class SemVerException extends RuntimeException {

    private final String errorCode;
    private final Integer index;

    public SemVerException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.index = null;
    }

    public SemVerException(String errorCode, String message, Integer index) {
        super(message);
        this.errorCode = errorCode;
        this.index = index;
    }

    public SemVerException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.index = null;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Integer getIndex() {
        return index;
    }
}
