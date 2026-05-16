package com.devtools.graphsort.test;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.graphsort.GraphEdge;
import com.devtools.graphsort.GraphSortException;
import com.devtools.graphsort.GraphSortMode;
import com.devtools.graphsort.GraphSortRequest;
import com.devtools.graphsort.GraphSortResult;
import com.devtools.graphsort.GraphSortService;
import com.devtools.graphsort.GraphSortResult.GraphSortStatus;

class GraphSortServiceCoreTest {

    private GraphSortService service;

    @BeforeEach
    void setUp() {
        service = new GraphSortService();
    }

    @Test
    void testSimpleDagTopoSort() {
        List<GraphEdge> edges = Arrays.asList(
                new GraphEdge("A", "B", 1),
                new GraphEdge("B", "C", 2),
                new GraphEdge("A", "C", 3)
        );

        GraphSortRequest request = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges,
                GraphSortMode.TOPO_SORT,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result = service.sort(request);

        assertNotNull(result);
        assertEquals(GraphSortStatus.SUCCESS, result.status());
        assertEquals(3, result.totalVertices());
        assertEquals(3, result.totalEdges());

        List<String> order = result.topoOrder();
        assertNotNull(order);
        int idxA = order.indexOf("A");
        int idxB = order.indexOf("B");
        int idxC = order.indexOf("C");
        assertTrue(idxA >= 0);
        assertTrue(idxB >= 0);
        assertTrue(idxC >= 0);
        assertTrue(idxA < idxB);
        assertTrue(idxB < idxC);
        assertTrue(idxA < idxC);
    }

    @Test
    void testEmptyGraph() {
        List<GraphEdge> edges = Arrays.asList();

        GraphSortRequest request = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges,
                GraphSortMode.TOPO_SORT,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result = service.sort(request);

        assertNotNull(result);
        assertEquals(GraphSortStatus.EMPTY_GRAPH, result.status());
        assertEquals(0, result.totalVertices());
        assertEquals(0, result.totalEdges());
        assertTrue(result.topoOrder().isEmpty());
    }

    @Test
    void testCycleDetection() {
        List<GraphEdge> edges = Arrays.asList(
                new GraphEdge("A", "B", 1),
                new GraphEdge("B", "C", 2),
                new GraphEdge("C", "A", 3)
        );

        GraphSortRequest request = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges,
                GraphSortMode.CYCLE_DETECT,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result = service.sort(request);

        assertNotNull(result);
        assertEquals(GraphSortStatus.CYCLE_DETECTED, result.status());
        assertFalse(result.cycleWitness().isEmpty());
        assertTrue(result.topoOrder().isEmpty());
    }

    @Test
    void testSelfLoop() {
        List<GraphEdge> edges = Arrays.asList(
                new GraphEdge("A", "A", 1)
        );

        GraphSortRequest request = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges,
                GraphSortMode.CYCLE_DETECT,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result = service.sort(request);

        assertNotNull(result);
        assertEquals(1, result.totalVertices());
        assertEquals(1, result.totalEdges());
    }

    @Test
    void testDuplicateEdgesIgnored() {
        List<GraphEdge> edges = Arrays.asList(
                new GraphEdge("A", "B", 1),
                new GraphEdge("A", "B", 2)
        );

        GraphSortRequest request = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges,
                GraphSortMode.TOPO_SORT,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result = service.sort(request);

        assertNotNull(result);
        assertEquals(2, result.totalVertices());
        assertEquals(1, result.totalEdges());
    }

    @Test
    void testInvalidEdgeReference() {
        List<GraphEdge> edges = Arrays.asList(
                new GraphEdge("A", "B", 1),
                new GraphEdge(null, "C", 2),
                new GraphEdge("D", "", 3)
        );

        GraphSortRequest request = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges,
                GraphSortMode.TOPO_SORT,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result = service.sort(request);

        assertNotNull(result);
        assertEquals(GraphSortStatus.INVALID_EDGES, result.status());
        assertEquals(2, result.invalidEdges().size());
    }

    @Test
    void testStabilityKeySorting() {
        List<GraphEdge> edges = Arrays.asList(
                new GraphEdge("A", "C", 3),
                new GraphEdge("B", "C", 1),
                new GraphEdge("D", "C", 2)
        );

        GraphSortRequest request = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges,
                GraphSortMode.BATCH_LAYERS,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result = service.sort(request);

        assertNotNull(result);
        assertEquals(GraphSortStatus.SUCCESS, result.status());

        List<List<String>> layers = result.batchLayers();
        assertEquals(2, layers.size());

        List<String> firstLayer = layers.get(0);
        assertTrue(firstLayer.contains("A"));
        assertTrue(firstLayer.contains("B"));
        assertTrue(firstLayer.contains("D"));
    }

    @Test
    void testBatchLayers() {
        List<GraphEdge> edges = Arrays.asList(
                new GraphEdge("A", "B", 1),
                new GraphEdge("A", "C", 2),
                new GraphEdge("B", "D", 3),
                new GraphEdge("C", "D", 4)
        );

        GraphSortRequest request = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges,
                GraphSortMode.BATCH_LAYERS,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result = service.sort(request);

        assertNotNull(result);
        assertEquals(GraphSortStatus.SUCCESS, result.status());

        List<List<String>> layers = result.batchLayers();
        assertEquals(3, layers.size());
        assertEquals(1, layers.get(0).size());
        assertTrue(layers.get(0).contains("A"));
        assertEquals(2, layers.get(1).size());
        assertTrue(layers.get(1).contains("B"));
        assertTrue(layers.get(1).contains("C"));
        assertEquals(1, layers.get(2).size());
        assertTrue(layers.get(2).contains("D"));
    }

    @Test
    void testIncrementalMode() {
        List<GraphEdge> edges1 = Arrays.asList(
                new GraphEdge("A", "B", 1)
        );

        GraphSortRequest request1 = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges1,
                GraphSortMode.TOPO_SORT,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result1 = service.sort(request1);
        assertEquals(2, result1.totalVertices());
        assertEquals(1, result1.totalEdges());

        List<GraphEdge> edges2 = Arrays.asList(
                new GraphEdge("B", "C", 2)
        );

        GraphSortRequest request2 = new GraphSortRequest(
                GraphSortMode.INCREMENTAL,
                edges2,
                GraphSortMode.TOPO_SORT,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result2 = service.sort(request2);
        assertEquals(3, result2.totalVertices());
        assertEquals(2, result2.totalEdges());
    }

    @Test
    void testCapacityExceededVertices() {
        List<GraphEdge> edges = Arrays.asList(
                new GraphEdge("A", "B", 1),
                new GraphEdge("C", "D", 2),
                new GraphEdge("E", "F", 3)
        );

        GraphSortRequest request = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges,
                GraphSortMode.TOPO_SORT,
                5,
                1000,
                100,
                null
        );

        assertThrows(GraphSortException.class, () -> service.sort(request));
    }

    @Test
    void testCycleDetectOnDag() {
        List<GraphEdge> edges = Arrays.asList(
                new GraphEdge("A", "B", 1),
                new GraphEdge("B", "C", 2)
        );

        GraphSortRequest request = new GraphSortRequest(
                GraphSortMode.FULL_REBUILD,
                edges,
                GraphSortMode.CYCLE_DETECT,
                100,
                1000,
                100,
                null
        );

        GraphSortResult result = service.sort(request);

        assertEquals(GraphSortStatus.SUCCESS, result.status());
        assertTrue(result.cycleWitness().isEmpty());
    }
}
