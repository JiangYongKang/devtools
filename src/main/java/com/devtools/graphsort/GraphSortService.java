package com.devtools.graphsort;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

import org.springframework.stereotype.Service;

@Service
public class GraphSortService {

    public static final int MAX_VERTICES_DEFAULT = 100000;
    public static final int MAX_EDGES_DEFAULT = 500000;
    public static final int MAX_BATCH_SIZE_DEFAULT = 1000;
    public static final String ERROR_CODE_CYCLE_DETECTED = "CYCLE_DETECTED";
    public static final String ERROR_CODE_INVALID_EDGE_REFERENCE = "INVALID_EDGE_REFERENCE";
    public static final String ERROR_CODE_CAPACITY_EXCEEDED = "CAPACITY_EXCEEDED";
    public static final String ERROR_CODE_INCREMENTAL_CONFLICT = "INCREMENTAL_CONFLICT";
    public static final String ERROR_CODE_INVALID_PARAMETER = "INVALID_PARAMETER";
    public static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";

    private final ReadWriteLock graphLock = new ReentrantReadWriteLock();
    private final Map<String, VertexData> adjacencyMap = new HashMap<>();
    private final Set<EdgeKey> edgeSet = new HashSet<>();
    private int vertexCount = 0;
    private int edgeCount = 0;
    private final AtomicLong snapshotVersion = new AtomicLong(0);

    public static int getMaxVerticesDefault() {
        return MAX_VERTICES_DEFAULT;
    }

    public static int getMaxEdgesDefault() {
        return MAX_EDGES_DEFAULT;
    }

    public static int getMaxBatchSizeDefault() {
        return MAX_BATCH_SIZE_DEFAULT;
    }

    public GraphSortResult sort(GraphSortRequest request) {
        if (request == null) {
            throw new GraphSortException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.edges() == null) {
            throw new GraphSortException(ERROR_CODE_NULL_INPUT, "Edges cannot be null");
        }

        int maxVertices = request.maxVertices();
        int maxEdges = request.maxEdges();

        GraphSortMode mode = request.mode();
        GraphSortMode operation = request.effectiveOperation();

        if (mode == GraphSortMode.FULL_REBUILD) {
            resetGraph();
        }

        List<GraphEdge> invalidEdges = new ArrayList<>();
        List<GraphEdge> validEdges = new ArrayList<>();
        String lastVertexAdded = null;

        graphLock.writeLock().lock();
        try {
            for (GraphEdge edge : request.edges()) {
                if (edge == null) {
                    continue;
                }
                String from = edge.fromVertex();
                String to = edge.toVertex();

                if (from == null || from.trim().isEmpty() || to == null || to.trim().isEmpty()) {
                    invalidEdges.add(edge);
                    continue;
                }

                if (from.equals(to)) {
                    EdgeKey edgeKey = new EdgeKey(from, to);
                    if (!edgeSet.contains(edgeKey)) {
                        VertexData vertexData = getOrCreateVertex(from, maxVertices);
                        if (vertexData == null) {
                            throw new GraphSortException(ERROR_CODE_CAPACITY_EXCEEDED,
                                    "Vertex capacity exceeded: " + maxVertices);
                        }
                        if (edgeCount >= maxEdges) {
                            throw new GraphSortException(ERROR_CODE_CAPACITY_EXCEEDED,
                                    "Edge capacity exceeded: " + maxEdges);
                        }
                        vertexData.addOutgoing(to, edge.stabilityKey());
                        vertexData.addIncoming(from);
                        edgeSet.add(edgeKey);
                        edgeCount++;
                        validEdges.add(edge);
                        if (lastVertexAdded == null || from.compareTo(lastVertexAdded) > 0) {
                            lastVertexAdded = from;
                        }
                    }
                    continue;
                }

                EdgeKey edgeKey = new EdgeKey(from, to);
                if (edgeSet.contains(edgeKey)) {
                    continue;
                }

                VertexData fromData = getOrCreateVertex(from, maxVertices);
                if (fromData == null) {
                    throw new GraphSortException(ERROR_CODE_CAPACITY_EXCEEDED,
                            "Vertex capacity exceeded: " + maxVertices);
                }

                VertexData toData = getOrCreateVertex(to, maxVertices);
                if (toData == null) {
                    throw new GraphSortException(ERROR_CODE_CAPACITY_EXCEEDED,
                            "Vertex capacity exceeded: " + maxVertices);
                }

                if (edgeCount >= maxEdges) {
                    throw new GraphSortException(ERROR_CODE_CAPACITY_EXCEEDED,
                            "Edge capacity exceeded: " + maxEdges);
                }

                fromData.addOutgoing(to, edge.stabilityKey());
                toData.addIncoming(from);
                edgeSet.add(edgeKey);
                edgeCount++;
                validEdges.add(edge);

                if (lastVertexAdded == null || from.compareTo(lastVertexAdded) > 0) {
                    lastVertexAdded = from;
                }
                if (to.compareTo(lastVertexAdded) > 0) {
                    lastVertexAdded = to;
                }
            }

            snapshotVersion.incrementAndGet();
        } finally {
            graphLock.writeLock().unlock();
        }

        if (!invalidEdges.isEmpty()) {
            return new GraphSortResult(
                    GraphSortResult.GraphSortStatus.INVALID_EDGES,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    false,
                    null,
                    Collections.emptyList(),
                    vertexCount,
                    edgeCount,
                    invalidEdges,
                    lastVertexAdded
            );
        }

        if (vertexCount == 0 && edgeCount == 0) {
            return new GraphSortResult(
                    GraphSortResult.GraphSortStatus.EMPTY_GRAPH,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    false,
                    null,
                    Collections.emptyList(),
                    0,
                    0,
                    Collections.emptyList(),
                    null
            );
        }

        if (operation == GraphSortMode.CYCLE_DETECT) {
            List<GraphEdge> cycleWitness = detectCycle();
            if (!cycleWitness.isEmpty()) {
                return new GraphSortResult(
                        GraphSortResult.GraphSortStatus.CYCLE_DETECTED,
                        Collections.emptyList(),
                        Collections.emptyList(),
                        false,
                        null,
                        cycleWitness,
                        vertexCount,
                        edgeCount,
                        Collections.emptyList(),
                        lastVertexAdded
                );
            }
            return new GraphSortResult(
                    GraphSortResult.GraphSortStatus.SUCCESS,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    false,
                    null,
                    Collections.emptyList(),
                    vertexCount,
                    edgeCount,
                    Collections.emptyList(),
                    lastVertexAdded
            );
        }

        List<GraphEdge> cycleWitness = detectCycle();
        if (!cycleWitness.isEmpty()) {
            return new GraphSortResult(
                    GraphSortResult.GraphSortStatus.CYCLE_DETECTED,
                    Collections.emptyList(),
                    Collections.emptyList(),
                    false,
                    null,
                    cycleWitness,
                    vertexCount,
                    edgeCount,
                    Collections.emptyList(),
                    lastVertexAdded
            );
        }

        if (operation == GraphSortMode.BATCH_LAYERS || operation == GraphSortMode.TOPO_SORT) {
            int maxBatchSize = request.maxBatchSize();
            return computeBatches(operation, maxBatchSize, lastVertexAdded);
        }

        if (operation == GraphSortMode.SUBGRAPH_EXTRACT && request.subgraphSpec() != null) {
            return extractSubgraph(request.subgraphSpec(), lastVertexAdded);
        }

        return computeTopoSort(lastVertexAdded);
    }

    private void resetGraph() {
        graphLock.writeLock().lock();
        try {
            adjacencyMap.clear();
            edgeSet.clear();
            vertexCount = 0;
            edgeCount = 0;
            snapshotVersion.incrementAndGet();
        } finally {
            graphLock.writeLock().unlock();
        }
    }

    private VertexData getOrCreateVertex(String id, int maxVertices) {
        VertexData data = adjacencyMap.get(id);
        if (data == null) {
            if (vertexCount >= maxVertices) {
                return null;
            }
            data = new VertexData();
            adjacencyMap.put(id, data);
            vertexCount++;
        }
        return data;
    }

    private List<GraphEdge> detectCycle() {
        graphLock.readLock().lock();
        try {
            Set<String> visited = new HashSet<>();
            Set<String> recursionStack = new HashSet<>();
            Map<String, String> parent = new HashMap<>();

            for (String vertexId : adjacencyMap.keySet()) {
                if (!visited.contains(vertexId)) {
                    List<GraphEdge> cycle = dfsDetectCycle(vertexId, visited, recursionStack, parent);
                    if (!cycle.isEmpty()) {
                        return cycle;
                    }
                }
            }
            return Collections.emptyList();
        } finally {
            graphLock.readLock().unlock();
        }
    }

    private List<GraphEdge> dfsDetectCycle(String current, Set<String> visited,
                                           Set<String> recursionStack, Map<String, String> parent) {
        visited.add(current);
        recursionStack.add(current);

        VertexData data = adjacencyMap.get(current);
        if (data != null) {
            List<String> sortedOutgoing = new ArrayList<>(data.getOutgoing().keySet());
            sortedOutgoing.sort(Comparator.naturalOrder());

            for (String neighbor : sortedOutgoing) {
                if (!visited.contains(neighbor)) {
                    parent.put(neighbor, current);
                    List<GraphEdge> cycle = dfsDetectCycle(neighbor, visited, recursionStack, parent);
                    if (!cycle.isEmpty()) {
                        return cycle;
                    }
                } else if (recursionStack.contains(neighbor)) {
                    List<GraphEdge> cycleEdges = new ArrayList<>();
                    List<String> cyclePath = new ArrayList<>();
                    String v = current;
                    while (v != null && !v.equals(neighbor)) {
                        cyclePath.add(v);
                        v = parent.get(v);
                    }
                    if (v != null) {
                        cyclePath.add(neighbor);
                        java.util.Collections.reverse(cyclePath);
                        for (int i = 0; i < cyclePath.size() - 1; i++) {
                            String from = cyclePath.get(i);
                            String to = cyclePath.get(i + 1);
                            VertexData fromData = adjacencyMap.get(from);
                            Integer stabilityKey = fromData != null ? fromData.getStabilityKey(to) : null;
                            cycleEdges.add(new GraphEdge(from, to, stabilityKey != null ? stabilityKey : 0));
                        }
                        String lastFrom = cyclePath.get(cyclePath.size() - 1);
                        String lastTo = cyclePath.get(0);
                        VertexData lastFromData = adjacencyMap.get(lastFrom);
                        Integer lastKey = lastFromData != null ? lastFromData.getStabilityKey(lastTo) : null;
                        cycleEdges.add(new GraphEdge(lastFrom, lastTo, lastKey != null ? lastKey : 0));
                    }
                    return cycleEdges;
                }
            }
        }

        recursionStack.remove(current);
        return Collections.emptyList();
    }

    private GraphSortResult computeTopoSort(String lastVertexAdded) {
        graphLock.readLock().lock();
        try {
            Map<String, Integer> inDegree = new HashMap<>();
            Queue<String> queue = new LinkedList<>();
            List<String> result = new ArrayList<>();

            for (Map.Entry<String, VertexData> entry : adjacencyMap.entrySet()) {
                String id = entry.getKey();
                VertexData data = entry.getValue();
                int deg = data.getIncoming().size();
                inDegree.put(id, deg);
                if (deg == 0) {
                    queue.add(id);
                }
            }

            while (!queue.isEmpty()) {
                List<String> level = new ArrayList<>(queue);
                queue.clear();

                level.sort((a, b) -> {
                    VertexData da = adjacencyMap.get(a);
                    VertexData db = adjacencyMap.get(b);
                    int comp = Integer.compare(
                            da != null ? da.getMinStabilityKey() : Integer.MAX_VALUE,
                            db != null ? db.getMinStabilityKey() : Integer.MAX_VALUE
                    );
                    if (comp != 0) return comp;
                    return a.compareTo(b);
                });

                for (String vertex : level) {
                    result.add(vertex);
                    VertexData data = adjacencyMap.get(vertex);
                    if (data != null) {
                        for (String neighbor : data.getOutgoing().keySet()) {
                            int newDegree = inDegree.merge(neighbor, -1, Integer::sum);
                            if (newDegree == 0) {
                                queue.add(neighbor);
                            }
                        }
                    }
                }
            }

            return new GraphSortResult(
                    GraphSortResult.GraphSortStatus.SUCCESS,
                    result,
                    Collections.emptyList(),
                    false,
                    null,
                    Collections.emptyList(),
                    vertexCount,
                    edgeCount,
                    Collections.emptyList(),
                    lastVertexAdded
            );
        } finally {
            graphLock.readLock().unlock();
        }
    }

    private GraphSortResult computeBatches(GraphSortMode operation, int maxBatchSize, String lastVertexAdded) {
        graphLock.readLock().lock();
        try {
            Map<String, Integer> inDegree = new HashMap<>();
            Queue<String> queue = new LinkedList<>();
            List<String> topoOrder = new ArrayList<>();
            List<List<String>> layers = new ArrayList<>();

            for (Map.Entry<String, VertexData> entry : adjacencyMap.entrySet()) {
                String id = entry.getKey();
                VertexData data = entry.getValue();
                int deg = data.getIncoming().size();
                inDegree.put(id, deg);
                if (deg == 0) {
                    queue.add(id);
                }
            }

            boolean truncated = false;
            Integer truncatedAtLevel = null;
            int levelNum = 0;

            while (!queue.isEmpty()) {
                List<String> currentLevel = new ArrayList<>(queue);
                queue.clear();

                currentLevel.sort((a, b) -> {
                    VertexData da = adjacencyMap.get(a);
                    VertexData db = adjacencyMap.get(b);
                    int comp = Integer.compare(
                            da != null ? da.getMinStabilityKey() : Integer.MAX_VALUE,
                            db != null ? db.getMinStabilityKey() : Integer.MAX_VALUE
                    );
                    if (comp != 0) return comp;
                    return a.compareTo(b);
                });

                if (layers.size() >= maxBatchSize) {
                    truncated = true;
                    truncatedAtLevel = levelNum;
                    break;
                }

                for (String vertex : currentLevel) {
                    topoOrder.add(vertex);
                    VertexData data = adjacencyMap.get(vertex);
                    if (data != null) {
                        for (String neighbor : data.getOutgoing().keySet()) {
                            int newDegree = inDegree.merge(neighbor, -1, Integer::sum);
                            if (newDegree == 0) {
                                queue.add(neighbor);
                            }
                        }
                    }
                }

                layers.add(new ArrayList<>(currentLevel));
                levelNum++;
            }

            if (operation == GraphSortMode.TOPO_SORT) {
                return new GraphSortResult(
                        GraphSortResult.GraphSortStatus.SUCCESS,
                        topoOrder,
                        layers,
                        truncated,
                        truncatedAtLevel,
                        Collections.emptyList(),
                        vertexCount,
                        edgeCount,
                        Collections.emptyList(),
                        lastVertexAdded
                );
            }

            return new GraphSortResult(
                    GraphSortResult.GraphSortStatus.SUCCESS,
                    topoOrder,
                    layers,
                    truncated,
                    truncatedAtLevel,
                    Collections.emptyList(),
                    vertexCount,
                    edgeCount,
                    Collections.emptyList(),
                    lastVertexAdded
            );
        } finally {
            graphLock.readLock().unlock();
        }
    }

    private GraphSortResult extractSubgraph(GraphSubgraphSpec spec, String lastVertexAdded) {
        graphLock.readLock().lock();
        try {
            Set<String> subgraphVertices = new LinkedHashSet<>();
            List<GraphEdge> subgraphEdges = new ArrayList<>();

            if (spec.sourceVertices() != null) {
                for (String source : spec.sourceVertices()) {
                    bfsReachable(source, subgraphVertices, subgraphEdges, spec.maxDepth());
                }
            }

            if (spec.targetVertices() != null) {
                for (String target : spec.targetVertices()) {
                    reverseBfsReachable(target, subgraphVertices, subgraphEdges, spec.maxDepth());
                }
            }

            return new GraphSortResult(
                    GraphSortResult.GraphSortStatus.SUCCESS,
                    new ArrayList<>(subgraphVertices),
                    Collections.emptyList(),
                    false,
                    null,
                    Collections.emptyList(),
                    subgraphVertices.size(),
                    subgraphEdges.size(),
                    Collections.emptyList(),
                    lastVertexAdded
            );
        } finally {
            graphLock.readLock().unlock();
        }
    }

    private void bfsReachable(String start, Set<String> visited, List<GraphEdge> edges, Integer maxDepth) {
        Queue<String> queue = new LinkedList<>();
        Map<String, Integer> depth = new HashMap<>();
        queue.add(start);
        depth.put(start, 0);
        visited.add(start);

        while (!queue.isEmpty()) {
            String current = queue.poll();
            int currentDepth = depth.get(current);
            if (maxDepth != null && currentDepth >= maxDepth) {
                continue;
            }

            VertexData data = adjacencyMap.get(current);
            if (data == null) continue;

            for (Map.Entry<String, Integer> entry : data.getOutgoing().entrySet()) {
                String neighbor = entry.getKey();
                Integer stabilityKey = entry.getValue();
                if (!visited.contains(neighbor)) {
                    visited.add(neighbor);
                    depth.put(neighbor, currentDepth + 1);
                    queue.add(neighbor);
                }
                edges.add(new GraphEdge(current, neighbor, stabilityKey));
            }
        }
    }

    private void reverseBfsReachable(String start, Set<String> visited, List<GraphEdge> edges, Integer maxDepth) {
        Queue<String> queue = new LinkedList<>();
        Map<String, Integer> depth = new HashMap<>();
        queue.add(start);
        depth.put(start, 0);
        visited.add(start);

        while (!queue.isEmpty()) {
            String current = queue.poll();
            int currentDepth = depth.get(current);
            if (maxDepth != null && currentDepth >= maxDepth) {
                continue;
            }

            VertexData data = adjacencyMap.get(current);
            if (data == null) continue;

            for (String predecessor : data.getIncoming()) {
                if (!visited.contains(predecessor)) {
                    visited.add(predecessor);
                    depth.put(predecessor, currentDepth + 1);
                    queue.add(predecessor);
                }
            }
        }
    }

    public void clear() {
        resetGraph();
    }

    public int getVertexCount() {
        return vertexCount;
    }

    public int getEdgeCount() {
        return edgeCount;
    }

    private static class VertexData {
        private final Map<String, Integer> outgoing;
        private final Set<String> incoming;

        public VertexData() {
            this.outgoing = new HashMap<>();
            this.incoming = new HashSet<>();
        }

        public void addOutgoing(String to, Integer stabilityKey) {
            outgoing.put(to, stabilityKey != null ? stabilityKey : Integer.MAX_VALUE);
        }

        public void addIncoming(String from) {
            incoming.add(from);
        }

        public Map<String, Integer> getOutgoing() {
            return outgoing;
        }

        public Set<String> getIncoming() {
            return incoming;
        }

        public Integer getStabilityKey(String neighbor) {
            return outgoing.get(neighbor);
        }

        public int getMinStabilityKey() {
            if (outgoing.isEmpty()) {
                return Integer.MAX_VALUE;
            }
            int min = Integer.MAX_VALUE;
            for (Integer key : outgoing.values()) {
                if (key != null && key < min) {
                    min = key;
                }
            }
            return min;
        }
    }

    private static class EdgeKey {
        private final String from;
        private final String to;

        public EdgeKey(String from, String to) {
            this.from = from;
            this.to = to;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            EdgeKey edgeKey = (EdgeKey) o;
            return from.equals(edgeKey.from) && to.equals(edgeKey.to);
        }

        @Override
        public int hashCode() {
            return from.hashCode() * 31 + to.hashCode();
        }
    }
}
