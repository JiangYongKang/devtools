package com.devtools.idstyle;

public record IdStyleConvertRequest(
        String identifier,
        IdStyle sourceStyle,
        IdStyle targetStyle
) {
}
