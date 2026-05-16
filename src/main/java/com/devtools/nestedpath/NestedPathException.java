package com.devtools.nestedpath;

public class NestedPathException extends RuntimeException {

    private final String errorCode;
    private final String path;
    private final int position;
    private final Object expected;
    private final Object actual;

    public NestedPathException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.path = null;
        this.position = -1;
        this.expected = null;
        this.actual = null;
    }

    public NestedPathException(String errorCode, String message, String path) {
        super(message);
        this.errorCode = errorCode;
        this.path = path;
        this.position = -1;
        this.expected = null;
        this.actual = null;
    }

    public NestedPathException(String errorCode, String message, String path, int position) {
        super(message);
        this.errorCode = errorCode;
        this.path = path;
        this.position = position;
        this.expected = null;
        this.actual = null;
    }

    public NestedPathException(String errorCode, String message, String path, Object expected, Object actual) {
        super(message);
        this.errorCode = errorCode;
        this.path = path;
        this.position = -1;
        this.expected = expected;
        this.actual = actual;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getPath() {
        return path;
    }

    public int getPosition() {
        return position;
    }

    public Object getExpected() {
        return expected;
    }

    public Object getActual() {
        return actual;
    }
}
