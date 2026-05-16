package com.devtools.graphsort.test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class GraphSortControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void testTopoSortSuccess() throws Exception {
        String requestBody = "{" +
                "\"mode\": \"FULL_REBUILD\"," +
                "\"operation\": \"TOPO_SORT\"," +
                "\"edges\": [" +
                "  {\"fromVertex\": \"A\", \"toVertex\": \"B\", \"stabilityKey\": 1}," +
                "  {\"fromVertex\": \"B\", \"toVertex\": \"C\", \"stabilityKey\": 2}," +
                "  {\"fromVertex\": \"A\", \"toVertex\": \"C\", \"stabilityKey\": 3}" +
                "]," +
                "\"maxVertices\": 100," +
                "\"maxEdges\": 1000" +
                "}";

        mockMvc.perform(post("/api/graphsort/sort")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.totalVertices").value(3))
                .andExpect(jsonPath("$.data.totalEdges").value(3))
                .andExpect(jsonPath("$.data.topoOrder", hasSize(3)));
    }

    @Test
    void testCycleDetection() throws Exception {
        String requestBody = "{" +
                "\"mode\": \"FULL_REBUILD\"," +
                "\"operation\": \"CYCLE_DETECT\"," +
                "\"edges\": [" +
                "  {\"fromVertex\": \"X\", \"toVertex\": \"Y\", \"stabilityKey\": 1}," +
                "  {\"fromVertex\": \"Y\", \"toVertex\": \"Z\", \"stabilityKey\": 2}," +
                "  {\"fromVertex\": \"Z\", \"toVertex\": \"X\", \"stabilityKey\": 3}" +
                "]" +
                "}";

        mockMvc.perform(post("/api/graphsort/sort")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("CYCLE_DETECTED"))
                .andExpect(jsonPath("$.data.cycleWitness", not(empty())))
                .andExpect(jsonPath("$.data.topoOrder", empty()));
    }

    @Test
    void testEmptyGraph() throws Exception {
        String requestBody = "{" +
                "\"mode\": \"FULL_REBUILD\"," +
                "\"operation\": \"TOPO_SORT\"," +
                "\"edges\": []" +
                "}";

        mockMvc.perform(post("/api/graphsort/sort")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("EMPTY_GRAPH"))
                .andExpect(jsonPath("$.data.totalVertices").value(0))
                .andExpect(jsonPath("$.data.totalEdges").value(0));
    }

    @Test
    void testInvalidEdgeReference() throws Exception {
        String requestBody = "{" +
                "\"mode\": \"FULL_REBUILD\"," +
                "\"operation\": \"TOPO_SORT\"," +
                "\"edges\": [" +
                "  {\"fromVertex\": \"A\", \"toVertex\": \"B\", \"stabilityKey\": 1}," +
                "  {\"fromVertex\": null, \"toVertex\": \"C\", \"stabilityKey\": 2}" +
                "]" +
                "}";

        mockMvc.perform(post("/api/graphsort/sort")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("INVALID_EDGES"))
                .andExpect(jsonPath("$.data.invalidEdges", hasSize(1)));
    }

    @Test
    void testCapacityExceeded() throws Exception {
        String requestBody = "{" +
                "\"mode\": \"FULL_REBUILD\"," +
                "\"operation\": \"TOPO_SORT\"," +
                "\"maxVertices\": 3," +
                "\"edges\": [" +
                "  {\"fromVertex\": \"A\", \"toVertex\": \"B\", \"stabilityKey\": 1}," +
                "  {\"fromVertex\": \"C\", \"toVertex\": \"D\", \"stabilityKey\": 2}," +
                "  {\"fromVertex\": \"E\", \"toVertex\": \"F\", \"stabilityKey\": 3}" +
                "]" +
                "}";

        mockMvc.perform(post("/api/graphsort/sort")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("CAPACITY_EXCEEDED"));
    }

    @Test
    void testBatchLayers() throws Exception {
        String requestBody = "{" +
                "\"mode\": \"FULL_REBUILD\"," +
                "\"operation\": \"BATCH_LAYERS\"," +
                "\"maxBatchSize\": 10," +
                "\"edges\": [" +
                "  {\"fromVertex\": \"S1\", \"toVertex\": \"D1\", \"stabilityKey\": 1}," +
                "  {\"fromVertex\": \"S1\", \"toVertex\": \"D2\", \"stabilityKey\": 2}," +
                "  {\"fromVertex\": \"S2\", \"toVertex\": \"D3\", \"stabilityKey\": 3}" +
                "]" +
                "}";

        mockMvc.perform(post("/api/graphsort/sort")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.batchLayers", hasSize(2)));
    }

    @Test
    void testIncrementalMode() throws Exception {
        String requestBody1 = "{" +
                "\"mode\": \"FULL_REBUILD\"," +
                "\"operation\": \"TOPO_SORT\"," +
                "\"edges\": [" +
                "  {\"fromVertex\": \"A\", \"toVertex\": \"B\", \"stabilityKey\": 1}" +
                "]" +
                "}";

        mockMvc.perform(post("/api/graphsort/sort")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalVertices").value(2))
                .andExpect(jsonPath("$.data.totalEdges").value(1));

        String requestBody2 = "{" +
                "\"mode\": \"INCREMENTAL\"," +
                "\"operation\": \"TOPO_SORT\"," +
                "\"edges\": [" +
                "  {\"fromVertex\": \"B\", \"toVertex\": \"C\", \"stabilityKey\": 2}" +
                "]" +
                "}";

        mockMvc.perform(post("/api/graphsort/sort")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalVertices").value(3))
                .andExpect(jsonPath("$.data.totalEdges").value(2));
    }

    @Test
    void testClearAndStats() throws Exception {
        String requestBody = "{" +
                "\"mode\": \"FULL_REBUILD\"," +
                "\"operation\": \"TOPO_SORT\"," +
                "\"edges\": [" +
                "  {\"fromVertex\": \"A\", \"toVertex\": \"B\", \"stabilityKey\": 1}" +
                "]" +
                "}";

        mockMvc.perform(post("/api/graphsort/sort")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/graphsort/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.vertexCount").value(2))
                .andExpect(jsonPath("$.data.edgeCount").value(1));

        mockMvc.perform(post("/api/graphsort/clear"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/graphsort/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.vertexCount").value(0))
                .andExpect(jsonPath("$.data.edgeCount").value(0));
    }
}
