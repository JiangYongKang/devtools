package com.devtools.graphsort;

import java.util.List;

public record GraphSubgraphSpec(
        List<String> sourceVertices,
        List<String> targetVertices,
        Integer maxDepth
) {
}
