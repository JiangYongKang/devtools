package com.devtools.backoff;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/backoff")
public class BackoffController {

    private final BackoffService backoffService;

    @Autowired
    public BackoffController(BackoffService backoffService) {
        this.backoffService = backoffService;
    }

    @PostMapping("/generate")
    public ResponseEntity<ApiResponse<BackoffResult>> generate(
            @RequestBody BackoffRequest request
    ) {
        try {
            BackoffResult result = backoffService.generate(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (BackoffException e) {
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
