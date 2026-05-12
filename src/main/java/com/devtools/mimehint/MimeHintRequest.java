package com.devtools.mimehint;

import java.util.List;

public record MimeHintRequest(
        QueryDirection direction,
        List<String> keys,
        AmbiguityStrategy ambiguityStrategy,
        Boolean stripParameters,
        Integer maxKeyCount,
        Integer maxKeyLength
) {

    public enum QueryDirection {
        EXTENSION_TO_MIME,
        MIME_TO_EXTENSION
    }

    public enum AmbiguityStrategy {
        FIRST_ONLY,
        ALL,
        PREFERRED_ONLY
    }

    public MimeHintRequest {
        if (ambiguityStrategy == null) {
            ambiguityStrategy = AmbiguityStrategy.PREFERRED_ONLY;
        }
        if (stripParameters == null) {
            stripParameters = true;
        }
    }

    public boolean stripParametersOrDefault() {
        return stripParameters != null && stripParameters;
    }

    public AmbiguityStrategy ambiguityStrategyOrDefault() {
        return ambiguityStrategy != null ? ambiguityStrategy : AmbiguityStrategy.PREFERRED_ONLY;
    }
}
