package com.devtools.csvimport;

public enum ColumnConstraintType {
    NOT_NULL,
    NOT_BLANK,
    MAX_LENGTH,
    MIN_LENGTH,
    REGEX,
    IN,
    INTEGER,
    POSITIVE_INTEGER,
    DECIMAL,
    DATE,
    DATETIME,
    EMAIL,
    UUID
}
