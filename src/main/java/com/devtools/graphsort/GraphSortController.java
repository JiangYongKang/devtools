package com.devtools.graphsort;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/graphsort")
public class GraphSortController {

    private final GraphSortService graphSortService;

    @Autowired
    public GraphSortController(GraphSortService graphSortService) {
        this.graphSortService = graphSortService;
    }

    @PostMapping("/sort")
    public ResponseEntity<ApiResponse<GraphSortResult>> sort(
            @RequestBody GraphSortRequest request
    ) {
        try {
            GraphSortResult result = graphSortService.sort(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (GraphSortException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/clear")
    public ResponseEntity<ApiResponse<Void>> clear() {
        graphSortService.clear();
        return ResponseEntity.ok(ApiResponse.success(null));
    }

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<GraphStats>> stats() {
        GraphStats stats = new GraphStats(
                graphSortService.getVertexCount(),
                graphSortService.getEdgeCount()
        );
        return ResponseEntity.ok(ApiResponse.success(stats));
    }

    public record GraphStats(
            int vertexCount,
            int edgeCount
    ) {
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage
    ) {

        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null);
        }

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage) {
            return new ApiResponse<>(false, null, errorCode, errorMessage);
        }
    }
}
