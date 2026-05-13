package com.devtools.pagecursor;

public record PageRequest(
        Integer page,
        Integer size,
        String cursor,
        Boolean includeTotal
) {
    public PageRequest {
        if (page != null && cursor != null && !cursor.isBlank()) {
            throw new PageCursorException(
                    "MUTUALLY_EXCLUSIVE",
                    "page and cursor are mutually exclusive; use either offset-based or cursor-based pagination"
            );
        }
        if (size != null) {
            if (size <= 0) {
                throw new PageCursorException(
                        "INVALID_PAGE_SIZE",
                        "page size must be positive, got " + size,
                        size
                );
            }
            if (size > CursorCodec.MAX_PAGE_SIZE) {
                throw new PageCursorException(
                        "PAGE_SIZE_EXCEEDED",
                        "page size exceeds " + CursorCodec.MAX_PAGE_SIZE + ", got " + size,
                        size
                );
            }
        }
        if (page != null && page < 0) {
            throw new PageCursorException(
                    "INVALID_OFFSET",
                    "page must be non-negative, got " + page,
                    page
            );
        }
        if (cursor != null && cursor.length() > CursorCodec.MAX_CURSOR_BYTES) {
            throw new PageCursorException(
                    "CURSOR_TOO_LARGE",
                    "cursor exceeds " + CursorCodec.MAX_CURSOR_BYTES + " bytes",
                    cursor.length()
            );
        }
    }

    public int normalizedSize() {
        return size() != null ? size() : CursorCodec.DEFAULT_PAGE_SIZE;
    }

    public boolean isOffsetMode() {
        return page() != null || (cursor() == null || cursor().isBlank());
    }

    public boolean isCursorMode() {
        return cursor() != null && !cursor().isBlank();
    }
}
