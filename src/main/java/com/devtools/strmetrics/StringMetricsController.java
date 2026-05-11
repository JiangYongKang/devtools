package com.devtools.strmetrics;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/strmetrics")
public class StringMetricsController {

    private final StringMetricsService service;

    @Autowired
    public StringMetricsController(StringMetricsService service) {
        this.service = service;
    }

    @PostMapping("/measure")
    public ResponseEntity<ApiResponse<StringMetricsResult>> measure(@RequestBody StringMetricsRequest request) {
        try {
            StringMetricsResult result = service.measure(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (StringMetricsException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getSnippet()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), ""));
        }
    }

    @PostMapping("/batch")
    public ResponseEntity<ApiResponse<StringMetricsBatchResult>> batch(@RequestBody StringMetricsBatchRequest request) {
        try {
            StringMetricsBatchResult result = service.batchMeasure(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (StringMetricsException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getSnippet()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), ""));
        }
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            String snippet
    ) {
        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null);
        }

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage, String snippet) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, snippet);
        }
    }
}
