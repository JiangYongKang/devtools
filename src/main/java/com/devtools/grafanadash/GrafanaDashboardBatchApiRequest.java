package com.devtools.grafanadash;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Grafana Dashboard 批量校验请求。
 * 职责：承载多个 dashboard 校验请求。
 *
 * 批量条数上界：GrafanaDashboardLimits.MAX_BATCH_ITEMS，超过返回 SIZE_REJECTED。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GrafanaDashboardBatchApiRequest(
        List<GrafanaDashboardApiRequest> items
) {
}
