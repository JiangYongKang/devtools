package com.devtools.service.xml;

import java.util.List;

// 节点结构视图：根元素名、元素总数、最大嵌套深度及 XPath 式元素路径列表。
public record XmlStructureResult(
        String rootElementName,
        int totalElements,
        int maxDepth,
        List<String> elementPaths
) {
}
