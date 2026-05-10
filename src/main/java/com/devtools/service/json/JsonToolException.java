package com.devtools.service.json;

public class JsonToolException extends RuntimeException {

    private final String errorCode;
    private final String nodePath;

    public JsonToolException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.nodePath = "";
    }

    public JsonToolException(String errorCode, String message, String nodePath) {
        super(message);
        this.errorCode = errorCode;
        this.nodePath = nodePath != null ? nodePath : "";
    }

    public JsonToolException(String errorCode, String message, String nodePath, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.nodePath = nodePath != null ? nodePath : "";
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getNodePath() {
        return nodePath;
    }
}
