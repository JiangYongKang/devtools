package com.devtools.graphsort;

public record GraphEdge(
        String fromVertex,
        String toVertex,
        Integer stabilityKey
) {
}
