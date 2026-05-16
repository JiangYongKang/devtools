package com.devtools.graphsort;

public class GraphSortException extends RuntimeException {

    private final String errorCode;

    public GraphSortException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
