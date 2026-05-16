package com.devtools.tpqsatpreset;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/threadpool-preset")
public class ThreadPoolPresetController {

    private final ThreadPoolPresetService threadPoolPresetService;

    @Autowired
    public ThreadPoolPresetController(ThreadPoolPresetService threadPoolPresetService) {
        this.threadPoolPresetService = threadPoolPresetService;
    }

    @PostMapping("/submit/sync")
    public ResponseEntity<ApiResponse<Boolean>> submitSync(
            @RequestBody SubmitRequest request
    ) {
        try {
            Runnable noopTask = () -> {};
            boolean result = threadPoolPresetService.submitSync(
                    request.presetName(),
                    noopTask,
                    request.timeoutMs()
            );
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (ThreadPoolPresetException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/submit/async")
    public ResponseEntity<ApiResponse<Boolean>> submitAsync(
            @RequestBody SubmitRequest request
    ) {
        try {
            Runnable noopTask = () -> {};
            boolean result = threadPoolPresetService.submitAsync(
                    request.presetName(),
                    noopTask
            );
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (ThreadPoolPresetException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<ThreadPoolPresetService.HealthResult>> getHealth(
            @RequestParam String presetName
    ) {
        try {
            ThreadPoolPresetService.HealthResult result = threadPoolPresetService.getHealth(presetName);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (ThreadPoolPresetException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/shutdown")
    public ResponseEntity<ApiResponse<Void>> shutdownPool(
            @RequestParam String presetName
    ) {
        try {
            threadPoolPresetService.shutdownPool(presetName);
            return ResponseEntity.ok(ApiResponse.success(null));
        } catch (ThreadPoolPresetException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/metrics/reset")
    public ResponseEntity<ApiResponse<Void>> resetMetrics(
            @RequestParam String presetName
    ) {
        try {
            threadPoolPresetService.resetMetrics(presetName);
            return ResponseEntity.ok(ApiResponse.success(null));
        } catch (ThreadPoolPresetException e) {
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
