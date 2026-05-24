package com.devtools.composetopo;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Docker Compose YAML 服务依赖拓扑批量 HTTP 请求体。
 * 与单条请求的区别：批量支持部分失败索引，便于文档与 runbook 对齐。
 */
public record ComposeTopoBatchApiRequest(
        @JsonProperty("items") List<ComposeTopoApiRequest> items
) {
}
