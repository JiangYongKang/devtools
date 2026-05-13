package com.devtools.csvimport;

public class CsvImportException extends RuntimeException {

    private final String errorCode;

    public CsvImportException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public CsvImportException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
