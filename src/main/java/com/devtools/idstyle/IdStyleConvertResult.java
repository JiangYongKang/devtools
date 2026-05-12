package com.devtools.idstyle;

public record IdStyleConvertResult(
        String sourceIdentifier,
        IdStyle sourceStyle,
        IdStyle targetStyle,
        String result,
        int tokenCount
) {
}
