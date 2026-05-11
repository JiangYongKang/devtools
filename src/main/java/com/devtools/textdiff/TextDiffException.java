package com.devtools.textdiff;

public class TextDiffException extends RuntimeException {

    private final String errorCode;

    public TextDiffException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public TextDiffException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
