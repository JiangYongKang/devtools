package com.devtools.gqlbind;

import java.util.List;

/**
 * GraphQL 变量绑定检查批量请求体。
 * 支持批量 operation 与部分失败索引，便于 CI 闸门与 SDK 生成对齐。
 */
public record GqlBindBatchApiRequest(
        List<GqlBindApiRequest> items) {
}
