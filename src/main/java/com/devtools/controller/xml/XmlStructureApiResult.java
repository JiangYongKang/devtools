package com.devtools.controller.xml;

import java.util.List;

// 节点结构的 API 视图：映射自 Service 层的结构化结果，字段名稳定可版本化。
public record XmlStructureApiResult(
        String rootElementName,
        int totalElements,
        int maxDepth,
        List<String> elementPaths
) {
}
