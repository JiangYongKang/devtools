package com.devtools.composetopo;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Docker Compose YAML 服务依赖拓扑 HTTP 响应体。
 * 包含邻接表、分层启动序、环 witness、未知服务引用与截断标记。
 *
 * 字段命名空间与其他任务无复写。
 */
public record ComposeTopoApiResponse(
        @JsonProperty("composeId") String composeId,
        @JsonProperty("composeSubsetVersion") String composeSubsetVersion,
        @JsonProperty("topoRulesVersion") String topoRulesVersion,
        @JsonProperty("isEmptyServices") boolean isEmptyServices,
        @JsonProperty("serviceCount") int serviceCount,
        @JsonProperty("adjacencyList") Map<String, List<String>> adjacencyList,
        @JsonProperty("layeredStartupOrder") List<List<String>> layeredStartupOrder,
        @JsonProperty("hasCycle") boolean hasCycle,
        @JsonProperty("cycleWitness") List<String> cycleWitness,
        @JsonProperty("unknownServiceRefs") List<UnknownServiceRef> unknownServiceRefs,
        @JsonProperty("profilesPlaceholders") Map<String, List<String>> profilesPlaceholders,
        @JsonProperty("externalNetworks") List<String> externalNetworks,
        @JsonProperty("linksExtendsPlaceholders") List<String> linksExtendsPlaceholders,
        @JsonProperty("healthcheckPlaceholders") List<String> healthcheckPlaceholders,
        @JsonProperty("isTruncated") boolean isTruncated,
        @JsonProperty("truncationReason") String truncationReason,
        @JsonProperty("composeBytes") int composeBytes,
        @JsonProperty("success") boolean success
) {
    /**
     * 中文说明：未知服务引用记录。
     * 记录 depends_on 中引用的不存在的服务名及其位置。
     */
    public record UnknownServiceRef(
            @JsonProperty("fromService") String fromService,
            @JsonProperty("refService") String refService,
            @JsonProperty("refType") String refType
    ) {
    }
}
