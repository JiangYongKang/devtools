package com.devtools.service.xml;

// 工具执行结果：格式化/压缩后的输出字符串，以及可选的节点结构视图。
public record XmlToolResult(
        String output,
        XmlStructureResult structure
) {
}
