package com.devtools.cfgsnaprollback;

import java.util.Collections;
import java.util.List;

public record ValidationResult(
        boolean valid,
        String errorCode,
        String errorMessage,
        List<FieldError> fieldErrors
) {
    public static final int MAX_FIELD_ERRORS = 100;

    public record FieldError(
            String keyPath,
            String errorCode,
            String errorMessage
    ) {}

    public ValidationResult {
        if (fieldErrors == null) {
            fieldErrors = Collections.emptyList();
        } else if (fieldErrors.size() > MAX_FIELD_ERRORS) {
            fieldErrors = fieldErrors.subList(0, MAX_FIELD_ERRORS);
        }
        fieldErrors = Collections.unmodifiableList(fieldErrors);
    }

    public static ValidationResult success() {
        return new ValidationResult(true, null, null, Collections.emptyList());
    }

    public static ValidationResult failure(String errorCode, String errorMessage) {
        return new ValidationResult(false, errorCode, errorMessage, Collections.emptyList());
    }

    public static ValidationResult failure(String errorCode, String errorMessage, List<FieldError> fieldErrors) {
        return new ValidationResult(false, errorCode, errorMessage, fieldErrors);
    }

    public int fieldErrorCount() {
        return fieldErrors.size();
    }
}
