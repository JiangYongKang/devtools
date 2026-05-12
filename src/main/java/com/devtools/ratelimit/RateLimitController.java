package com.devtools.ratelimit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ratelimit")
public class RateLimitController {

    private final RateLimitService rateLimitService;

    @Autowired
    public RateLimitController(RateLimitService rateLimitService) {
        this.rateLimitService = rateLimitService;
    }

    @PostMapping("/acquire")
    public ResponseEntity<ApiResponse<RateLimitResult>> acquire(
            @RequestBody RateLimitRequest request
    ) {
        try {
            RateLimitResult result = rateLimitService.acquire(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RateLimitException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/batch")
    public ResponseEntity<ApiResponse<RateLimitBatchResult>> batch(
            @RequestBody RateLimitBatchRequest request
    ) {
        try {
            RateLimitBatchResult result = rateLimitService.acquireBatch(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RateLimitException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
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
