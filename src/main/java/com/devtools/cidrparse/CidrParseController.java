package com.devtools.cidrparse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cidrparse")
public class CidrParseController {

    private final CidrParseService cidrParseService;

    @Autowired
    public CidrParseController(CidrParseService cidrParseService) {
        this.cidrParseService = cidrParseService;
    }

    @PostMapping("/parse")
    public ResponseEntity<ApiResponse<CidrParseResult>> parse(
            @RequestBody CidrParseRequest request
    ) {
        try {
            CidrParseResult result = cidrParseService.parse(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (CidrParseException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    @PostMapping("/batch/parse")
    public ResponseEntity<ApiResponse<CidrBatchParseResult>> batchParse(
            @RequestBody CidrBatchParseRequest request
    ) {
        try {
            CidrBatchParseResult result = cidrParseService.batchParse(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (CidrParseException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            String errorComponent
    ) {

        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null);
        }

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage, String errorComponent) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, errorComponent);
        }
    }
}
