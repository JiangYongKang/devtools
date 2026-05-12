package com.devtools.sensword;

import java.util.List;

public record SensWordDetectRequest(
        String text,
        String dictVersion
) {
}
