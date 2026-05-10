package com.devtools.service.xml;

// XML 压缩请求参数：声明策略、注释策略及是否返回结构化视图。
public record XmlCompressRequest(
        String xmlString,
        XmlFormatRequest.DeclarationPolicy declarationPolicy,
        XmlFormatRequest.CommentPolicy commentPolicy,
        boolean includeStructure
) {

    public static XmlCompressRequest withDefaults(String xmlString) {
        return new XmlCompressRequest(
                xmlString,
                XmlFormatRequest.DeclarationPolicy.KEEP,
                XmlFormatRequest.CommentPolicy.KEEP,
                false
        );
    }
}
