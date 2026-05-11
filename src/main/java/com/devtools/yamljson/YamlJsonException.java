package com.devtools.yamljson;

public class YamlJsonException extends RuntimeException {

    private final String errorCode;
    private final int line;
    private final int column;
    private final String jsonPath;

    public YamlJsonException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.line = 0;
        this.column = 0;
        this.jsonPath = "$";
    }

    public YamlJsonException(String errorCode, String message, String jsonPath) {
        super(message);
        this.errorCode = errorCode;
        this.line = 0;
        this.column = 0;
        this.jsonPath = jsonPath != null ? jsonPath : "$";
    }

    public YamlJsonException(String errorCode, String message, int line, int column) {
        super(message);
        this.errorCode = errorCode;
        this.line = line;
        this.column = column;
        this.jsonPath = "$";
    }

    public YamlJsonException(String errorCode, String message, int line, int column, String jsonPath) {
        super(message);
        this.errorCode = errorCode;
        this.line = line;
        this.column = column;
        this.jsonPath = jsonPath != null ? jsonPath : "$";
    }

    public YamlJsonException(String errorCode, String message, int line, int column, String jsonPath, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.line = line;
        this.column = column;
        this.jsonPath = jsonPath != null ? jsonPath : "$";
    }

    public String getErrorCode() {
        return errorCode;
    }

    public int getLine() {
        return line;
    }

    public int getColumn() {
        return column;
    }

    public String getJsonPath() {
        return jsonPath;
    }
}
