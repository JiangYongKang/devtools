package com.devtools.tzschedbound;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tzschedbound")
public class TzSchedBoundController {

    private final TzSchedBoundService tzSchedBoundService;

    @Autowired
    public TzSchedBoundController(TzSchedBoundService tzSchedBoundService) {
        this.tzSchedBoundService = tzSchedBoundService;
    }

    @PostMapping("/calculate")
    public ResponseEntity<TzSchedBoundApiResponse<TzSchedBoundResult>> calculate(
            @RequestBody TzSchedBoundApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(TzSchedBoundApiResponse.error("NULL_INPUT", "Request cannot be null"));
            }

            TzSchedBoundResult result = tzSchedBoundService.calculateBoundary(request.toServiceRequest());
            return ResponseEntity.ok(TzSchedBoundApiResponse.success(result));
        } catch (TzSchedBoundException e) {
            return ResponseEntity.badRequest()
                    .body(TzSchedBoundApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(TzSchedBoundApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/batch")
    public ResponseEntity<TzSchedBoundApiResponse<TzSchedBoundBatchResult>> batch(
            @RequestBody TzSchedBoundBatchApiRequest request
    ) {
        try {
            if (request == null || request.items() == null || request.items().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(TzSchedBoundApiResponse.error("NULL_INPUT", "Items list cannot be empty"));
            }

            TzSchedBoundBatchResult result = tzSchedBoundService.calculateBatch(request.toServiceRequest());
            return ResponseEntity.ok(TzSchedBoundApiResponse.success(result));
        } catch (TzSchedBoundException e) {
            return ResponseEntity.badRequest()
                    .body(TzSchedBoundApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(TzSchedBoundApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
