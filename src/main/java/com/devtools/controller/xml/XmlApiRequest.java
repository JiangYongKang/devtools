package com.devtools.controller.xml;

// REST API 请求体：XML 格式化/压缩的输入参数，所有可选字段提供默认值。
public record XmlApiRequest(
        String xmlString,
        String indentType,
        Integer indentWidth,
        String declarationPolicy,
        String commentPolicy,
        Boolean includeStructure
) {
}
