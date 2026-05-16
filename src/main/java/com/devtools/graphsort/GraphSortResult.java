package com.devtools.graphsort;

import java.util.List;

public record GraphSortResult(
        GraphSortStatus status,
        List<String> topoOrder,
        List<List<String>> batchLayers,
        boolean truncated,
        Integer truncatedAtLevel,
        List<GraphEdge> cycleWitness,
        Integer totalVertices,
        Integer totalEdges,
        List<GraphEdge> invalidEdges,
        String lastVertexAdded
) {

    public enum GraphSortStatus {
        SUCCESS,
        EMPTY_GRAPH,
        CYCLE_DETECTED,
        INVALID_EDGES,
        CAPACITY_EXCEEDED,
        INCREMENTAL_CONFLICT
    }
}
