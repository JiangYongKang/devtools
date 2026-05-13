package com.devtools.streamexport;

public class StreamExportException extends RuntimeException {

    private final String errorCode;
    private final Long rowIndex;
    private final Long columnIndex;
    private final String fieldName;

    public StreamExportException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
        this.rowIndex = null;
        this.columnIndex = null;
        this.fieldName = null;
    }

    public StreamExportException(String errorCode, String message, Long rowIndex, Long columnIndex) {
        super(message);
        this.errorCode = errorCode;
        this.rowIndex = rowIndex;
        this.columnIndex = columnIndex;
        this.fieldName = null;
    }

    public StreamExportException(String errorCode, String message, String fieldName) {
        super(message);
        this.errorCode = errorCode;
        this.rowIndex = null;
        this.columnIndex = null;
        this.fieldName = fieldName;
    }

    public StreamExportException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.rowIndex = null;
        this.columnIndex = null;
        this.fieldName = null;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Long getRowIndex() {
        return rowIndex;
    }

    public Long getColumnIndex() {
        return columnIndex;
    }

    public String getFieldName() {
        return fieldName;
    }
}
