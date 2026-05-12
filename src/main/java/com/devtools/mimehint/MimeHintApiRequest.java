package com.devtools.mimehint;

import java.util.List;

public record MimeHintApiRequest(
        String direction,
        List<String> keys,
        String ambiguityStrategy,
        Boolean stripParameters,
        Integer maxKeyCount,
        Integer maxKeyLength
) {
}
