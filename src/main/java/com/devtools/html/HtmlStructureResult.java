package com.devtools.html;

import java.util.List;

public record HtmlStructureResult(
        String rootElementName,
        int totalElements,
        int maxDepth,
        List<String> elementPaths
) {
}
