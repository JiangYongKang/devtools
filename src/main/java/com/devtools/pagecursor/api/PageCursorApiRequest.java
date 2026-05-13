package com.devtools.pagecursor.api;

public record PageCursorApiRequest(
        Integer page,
        Integer size,
        String cursor,
        Boolean includeTotal
) {
}
