package com.devtools.restmock;

public record ValidationError(
        String errorCode,
        String errorMessage,
        Integer ruleIndex,
        String field,
        String snippet
) {
}
