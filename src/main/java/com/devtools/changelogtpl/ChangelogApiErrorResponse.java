package com.devtools.changelogtpl;

public record ChangelogApiErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        String placeholderName,
        Long actualSize,
        Long maxSize,
        String version
) {
    public static ChangelogApiErrorResponse create(ChangelogTemplateException e) {
        return new ChangelogApiErrorResponse(
                false,
                e.getErrorCode(),
                e.getMessage(),
                e.getPlaceholderName(),
                e.getActualSize(),
                e.getMaxSize(),
                "1.0.0"
        );
    }

    public static ChangelogApiErrorResponse create(String errorCode, String errorMessage) {
        return new ChangelogApiErrorResponse(
                false,
                errorCode,
                errorMessage,
                null,
                null,
                null,
                "1.0.0"
        );
    }
}
