package com.devtools.cliretrytpl;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cliretrytpl")
public class RetryTemplateController {

    private final RetryTemplateService retryTemplateService;

    @Autowired
    public RetryTemplateController(RetryTemplateService retryTemplateService) {
        this.retryTemplateService = retryTemplateService;
    }

    @PostMapping("/execute")
    public ResponseEntity<ApiResponse<RetryTemplateResult>> execute(
            @RequestBody RetryTemplateRequest request
    ) {
        try {
            RetryTemplateResult result = retryTemplateService.classifyAndExecute(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RetryTemplateException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/classify")
    public ResponseEntity<ApiResponse<ErrorClassification>> classifyError(
            @RequestParam String errorCode
    ) {
        try {
            ErrorClassification classification = retryTemplateService.classifyError(errorCode);
            return ResponseEntity.ok(ApiResponse.success(classification));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("CLASSIFICATION_ERROR", e.getMessage()));
        }
    }

    @PostMapping("/validate")
    public ResponseEntity<ApiResponse<Void>> validateConfig(
            @RequestBody RetryTemplateConfig config
    ) {
        try {
            retryTemplateService.validateConfig(config);
            return ResponseEntity.ok(ApiResponse.success(null));
        } catch (RetryTemplateException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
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
