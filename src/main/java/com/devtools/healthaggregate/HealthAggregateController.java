package com.devtools.healthaggregate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/health-aggregate")
public class HealthAggregateController {

    private final HealthAggregateService healthAggregateService;

    @Autowired
    public HealthAggregateController(HealthAggregateService healthAggregateService) {
        this.healthAggregateService = healthAggregateService;
    }

    @PostMapping("/check")
    public ResponseEntity<ApiResponse<HealthCheckResult>> check(@RequestBody HealthCheckRequest request) {
        try {
            HealthCheckResult result = healthAggregateService.aggregate(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (HealthAggregateException e) {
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
