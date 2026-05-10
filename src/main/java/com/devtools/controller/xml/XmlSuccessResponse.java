package com.devtools.controller.xml;

// REST 成功响应体：含处理后的输出字符串及可选的节点结构视图。
public record XmlSuccessResponse(
        boolean success,
        String output,
        XmlStructureApiResult structure
) {
    public static XmlSuccessResponse create(String output) {
        return new XmlSuccessResponse(true, output, null);
    }

    public static XmlSuccessResponse create(String output, XmlStructureApiResult structure) {
        return new XmlSuccessResponse(true, output, structure);
    }
}
