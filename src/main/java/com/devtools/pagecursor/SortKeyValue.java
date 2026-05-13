package com.devtools.pagecursor;

public record SortKeyValue(String name, Object value) {
    public SortKeyValue {
        if (name == null || name.isBlank()) {
            throw new PageCursorException("NULL_INPUT", "Sort key name cannot be blank");
        }
        if (value != null && !(value instanceof Long || value instanceof String)) {
            throw new PageCursorException("INVALID_CURSOR_VALUE", "Sort key value must be Long or String");
        }
    }
}
