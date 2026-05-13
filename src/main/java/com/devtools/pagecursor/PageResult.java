package com.devtools.pagecursor;

import java.util.List;

public record PageResult<T>(
        List<T> items,
        String nextCursor,
        Long total,
        Integer page,
        Integer size,
        boolean hasNext
) {
    public PageResult(List<T> items, String nextCursor, Long total, Integer page, Integer size) {
        this(
                items,
                nextCursor,
                total,
                page,
                size,
                nextCursor != null && !nextCursor.isBlank()
        );
    }
}
