package com.devtools.gqlbind;

/**
 * GraphQL 变量绑定检查请求体（单条）。
 * 字段与 DOC 请求字段表一一对应。
 */
public record GqlBindApiRequest(
        String documentId,
        String document,
        boolean failOnUndefined) {
}
