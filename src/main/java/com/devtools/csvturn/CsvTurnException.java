package com.devtools.csvturn;

public class CsvTurnException extends RuntimeException {

    private final String errorCode;
    private final Long offendingRowIndex;
    private final Long offendingColumnIndex;
    private final String offendingSnippet;

    public CsvTurnException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.offendingRowIndex = null;
        this.offendingColumnIndex = null;
        this.offendingSnippet = null;
    }

    public CsvTurnException(String errorCode, String message, Long rowIndex, Long columnIndex, String snippet) {
        super(message);
        this.errorCode = errorCode;
        this.offendingRowIndex = rowIndex;
        this.offendingColumnIndex = columnIndex;
        this.offendingSnippet = snippet;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Long getOffendingRowIndex() {
        return offendingRowIndex;
    }

    public Long getOffendingColumnIndex() {
        return offendingColumnIndex;
    }

    public String getOffendingSnippet() {
        return offendingSnippet;
    }
}
