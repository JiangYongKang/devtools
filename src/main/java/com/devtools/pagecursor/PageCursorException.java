package com.devtools.pagecursor;

public class PageCursorException extends RuntimeException {

    private final String errorCode;
    private final Object detail;

    public PageCursorException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.detail = null;
    }

    public PageCursorException(String errorCode, String message, Object detail) {
        super(message);
        this.errorCode = errorCode;
        this.detail = detail;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Object getDetail() {
        return detail;
    }
}
