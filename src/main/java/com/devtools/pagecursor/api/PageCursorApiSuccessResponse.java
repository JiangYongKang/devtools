package com.devtools.pagecursor.api;

import java.util.List;

public record PageCursorApiSuccessResponse<T>(
        boolean success,
        List<T> items,
        String nextCursor,
        Long total,
        Integer page,
        Integer size,
        boolean hasNext,
        String version
) {
    private static final String VERSION = "1.0.0";

    public static <T> PageCursorApiSuccessResponse<T> create(com.devtools.pagecursor.PageResult<T> result) {
        return new PageCursorApiSuccessResponse<>(
                true,
                result.items(),
                result.nextCursor(),
                result.total(),
                result.page(),
                result.size(),
                result.hasNext(),
                VERSION
        );
    }
}
