package com.devtools.graphqlfmt;

public class GraphqlFmtException extends RuntimeException {

    private final String errorCode;
    private final String snippet;
    private final Integer lineNumber;
    private final Integer columnNumber;

    public GraphqlFmtException(String errorCode, String message, String snippet) {
        super(message);
        this.errorCode = errorCode;
        this.snippet = snippet;
        this.lineNumber = null;
        this.columnNumber = null;
    }

    public GraphqlFmtException(String errorCode, String message, String snippet, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.snippet = snippet;
        this.lineNumber = null;
        this.columnNumber = null;
    }

    public GraphqlFmtException(String errorCode, String message, String snippet, Integer lineNumber, Integer columnNumber) {
        super(message);
        this.errorCode = errorCode;
        this.snippet = snippet;
        this.lineNumber = lineNumber;
        this.columnNumber = columnNumber;
    }

    public GraphqlFmtException(String errorCode, String message, String snippet, Integer lineNumber, Integer columnNumber, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.snippet = snippet;
        this.lineNumber = lineNumber;
        this.columnNumber = columnNumber;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getSnippet() {
        return snippet;
    }

    public Integer getLineNumber() {
        return lineNumber;
    }

    public Integer getColumnNumber() {
        return columnNumber;
    }
}
