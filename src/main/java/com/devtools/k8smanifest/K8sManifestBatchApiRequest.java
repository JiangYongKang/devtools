package com.devtools.k8smanifest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Kubernetes 清单批量校验 HTTP 请求体。
 * 批量条数上界：MAX_BATCH_ITEMS。
 */
public record K8sManifestBatchApiRequest(
        @JsonProperty("items") List<K8sManifestApiRequest> items
) {
}
