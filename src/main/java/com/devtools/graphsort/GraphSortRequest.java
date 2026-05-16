package com.devtools.graphsort;

import java.util.List;

public record GraphSortRequest(
        GraphSortMode mode,
        List<GraphEdge> edges,
        GraphSortMode operation,
        Integer maxVertices,
        Integer maxEdges,
        Integer maxBatchSize,
        GraphSubgraphSpec subgraphSpec
) {

    public GraphSortRequest {
        if (mode == null) {
            mode = GraphSortMode.FULL_REBUILD;
        }
        if (maxVertices == null) {
            maxVertices = GraphSortService.MAX_VERTICES_DEFAULT;
        }
        if (maxEdges == null) {
            maxEdges = GraphSortService.MAX_EDGES_DEFAULT;
        }
        if (maxBatchSize == null) {
            maxBatchSize = GraphSortService.MAX_BATCH_SIZE_DEFAULT;
        }
    }

    public GraphSortMode effectiveOperation() {
        return operation != null ? operation : GraphSortMode.TOPO_SORT;
    }
}
