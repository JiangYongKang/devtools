package com.devtools.service.xml;

// XML 格式化请求参数：缩进策略、声明策略、注释策略及是否返回结构化视图。
public record XmlFormatRequest(
        String xmlString,
        IndentType indentType,
        int indentWidth,
        DeclarationPolicy declarationPolicy,
        CommentPolicy commentPolicy,
        boolean includeStructure
) {

    public enum IndentType {
        SPACE, TAB
    }

    public enum DeclarationPolicy {
        KEEP, REMOVE, REWRITE
    }

    public enum CommentPolicy {
        KEEP, REMOVE
    }

    public static XmlFormatRequest withDefaults(String xmlString) {
        return new XmlFormatRequest(
                xmlString,
                IndentType.SPACE,
                2,
                DeclarationPolicy.KEEP,
                CommentPolicy.KEEP,
                false
        );
    }
}
