package com.devtools.pagecursor.api;

public record PageCursorApiErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        Object detail,
        int maxPageSize,
        int maxCursorBytes,
        String version
) {
    private static final String VERSION = "1.0.0";

    public static PageCursorApiErrorResponse create(String errorCode, String errorMessage) {
        return new PageCursorApiErrorResponse(
                false,
                errorCode,
                errorMessage,
                null,
                com.devtools.pagecursor.CursorCodec.MAX_PAGE_SIZE,
                com.devtools.pagecursor.CursorCodec.MAX_CURSOR_BYTES,
                VERSION
        );
    }

    public static PageCursorApiErrorResponse create(String errorCode, String errorMessage, Object detail) {
        return new PageCursorApiErrorResponse(
                false,
                errorCode,
                errorMessage,
                detail,
                com.devtools.pagecursor.CursorCodec.MAX_PAGE_SIZE,
                com.devtools.pagecursor.CursorCodec.MAX_CURSOR_BYTES,
                VERSION
        );
    }

    public static PageCursorApiErrorResponse create(com.devtools.pagecursor.PageCursorException ex) {
        return new PageCursorApiErrorResponse(
                false,
                ex.getErrorCode(),
                ex.getMessage(),
                ex.getDetail(),
                com.devtools.pagecursor.CursorCodec.MAX_PAGE_SIZE,
                com.devtools.pagecursor.CursorCodec.MAX_CURSOR_BYTES,
                VERSION
        );
    }
}
