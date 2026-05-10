package com.devtools.css;

public class CssToolException extends RuntimeException {

    private final String errorCode;
    private final String nodePath;
    private final Integer lineNumber;
    private final Integer columnNumber;

    public CssToolException(String errorCode, String message, String nodePath) {
        super(message);
        this.errorCode = errorCode;
        this.nodePath = nodePath;
        this.lineNumber = null;
        this.columnNumber = null;
    }

    public CssToolException(String errorCode, String message, String nodePath, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.nodePath = nodePath;
        this.lineNumber = null;
        this.columnNumber = null;
    }

    public CssToolException(String errorCode, String message, String nodePath, Integer lineNumber, Integer columnNumber) {
        super(message);
        this.errorCode = errorCode;
        this.nodePath = nodePath;
        this.lineNumber = lineNumber;
        this.columnNumber = columnNumber;
    }

    public CssToolException(String errorCode, String message, String nodePath, Integer lineNumber, Integer columnNumber, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.nodePath = nodePath;
        this.lineNumber = lineNumber;
        this.columnNumber = columnNumber;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getNodePath() {
        return nodePath;
    }

    public Integer getLineNumber() {
        return lineNumber;
    }

    public Integer getColumnNumber() {
        return columnNumber;
    }
}
