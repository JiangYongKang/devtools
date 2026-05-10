package com.devtools.controller.xml;

// REST 错误响应体：稳定字段名，含节点路径及行列号，便于调用方定位问题。
public record XmlErrorResponse(
        boolean success,
        String errorCode,
        String errorMessage,
        String nodePath,
        Integer lineNumber,
        Integer columnNumber
) {
    public static XmlErrorResponse create(
            String errorCode,
            String errorMessage,
            String nodePath,
            Integer lineNumber,
            Integer columnNumber
    ) {
        return new XmlErrorResponse(false, errorCode, errorMessage, nodePath, lineNumber, columnNumber);
    }
}
