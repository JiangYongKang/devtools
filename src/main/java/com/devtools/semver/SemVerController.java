package com.devtools.semver;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/semver")
public class SemVerController {

    private final SemVerService semVerService;

    @Autowired
    public SemVerController(SemVerService semVerService) {
        this.semVerService = semVerService;
    }

    @PostMapping("/compare")
    public ResponseEntity<ApiResponse<SemVerCompareResult>> compare(
            @RequestBody SemVerCompareRequest request
    ) {
        try {
            SemVerCompareResult result = semVerService.compare(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (SemVerException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/sort")
    public ResponseEntity<ApiResponse<SemVerCompareResult>> sort(
            @RequestBody SemVerCompareRequest request
    ) {
        try {
            SemVerCompareResult result = semVerService.sort(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (SemVerException e) {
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
