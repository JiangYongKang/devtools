package com.devtools.helmvalues;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Helm Values 批量合并 HTTP 请求体。
 * 支持批量处理多组 values 对，便于 PR 闸门一次审查多个环境叠加。
 *
 * 批量对数上界：MAX_BATCH_PAIRS，超过直接返回 SIZE_REJECTED。
 */
public record HelmValuesBatchApiRequest(
        @JsonProperty("items") List<HelmValuesApiRequest> items
) {
}
