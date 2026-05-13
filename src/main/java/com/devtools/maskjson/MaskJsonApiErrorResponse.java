package com.devtools.maskjson;

public record MaskJsonApiErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        Long actualSize,
        Long maxSize,
        Integer actualDepth,
        Integer maxDepth,
        String conflictingKey,
        String firstRule,
        String secondRule,
        String version
) {

    public static MaskJsonApiErrorResponse create(String errorCode, String errorMessage) {
        return new MaskJsonApiErrorResponse(
                false,
                errorCode,
                errorMessage,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "1.0.0"
        );
    }

    public static MaskJsonApiErrorResponse create(MaskJsonException e) {
        return new MaskJsonApiErrorResponse(
                false,
                e.getErrorCode(),
                e.getMessage(),
                e.getActualSize(),
                e.getMaxSize(),
                e.getActualDepth(),
                e.getMaxDepth(),
                e.getConflictingKey(),
                e.getFirstRule(),
                e.getSecondRule(),
                "1.0.0"
        );
    }
}
