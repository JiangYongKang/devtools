package com.devtools.circuitbox;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/circuit-breaker")
public class CircuitBreakerController {

    private final CircuitBreakerService circuitBreakerService;

    @Autowired
    public CircuitBreakerController(CircuitBreakerService circuitBreakerService) {
        this.circuitBreakerService = circuitBreakerService;
    }

    @PostMapping("/create")
    public ResponseEntity<ApiResponse<CircuitBreakerResult>> create(
            @RequestBody CircuitBreakerConfig request
    ) {
        try {
            CircuitBreakerResult result = circuitBreakerService.getOrCreate(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (CircuitBreakerException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/acquire")
    public ResponseEntity<ApiResponse<CircuitBreakerResult>> acquire(
            @RequestBody KeyRequest request
    ) {
        try {
            if (request == null || request.key() == null) {
                throw new CircuitBreakerException("NULL_INPUT", "Key cannot be null");
            }
            CircuitBreakerResult result = circuitBreakerService.acquire(request.key());
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (CircuitBreakerException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/success")
    public ResponseEntity<ApiResponse<CircuitBreakerResult>> recordSuccess(
            @RequestBody KeyRequest request
    ) {
        try {
            if (request == null || request.key() == null) {
                throw new CircuitBreakerException("NULL_INPUT", "Key cannot be null");
            }
            CircuitBreakerResult result = circuitBreakerService.recordSuccess(request.key());
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (CircuitBreakerException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/failure")
    public ResponseEntity<ApiResponse<CircuitBreakerResult>> recordFailure(
            @RequestBody KeyRequest request
    ) {
        try {
            if (request == null || request.key() == null) {
                throw new CircuitBreakerException("NULL_INPUT", "Key cannot be null");
            }
            CircuitBreakerResult result = circuitBreakerService.recordFailure(request.key());
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (CircuitBreakerException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/reset")
    public ResponseEntity<ApiResponse<CircuitBreakerResult>> reset(
            @RequestBody KeyRequest request
    ) {
        try {
            if (request == null || request.key() == null) {
                throw new CircuitBreakerException("NULL_INPUT", "Key cannot be null");
            }
            CircuitBreakerResult result = circuitBreakerService.reset(request.key());
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (CircuitBreakerException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    public record KeyRequest(String key) {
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
