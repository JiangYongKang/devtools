package com.devtools.baseradix;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/baseradix")
public class BaseRadixController {

    private final BaseRadixService baseRadixService;

    @Autowired
    public BaseRadixController(BaseRadixService baseRadixService) {
        this.baseRadixService = baseRadixService;
    }

    @PostMapping("/convert")
    public ResponseEntity<ApiResponse<BaseRadixConvertResult>> convert(
            @RequestBody BaseRadixConvertRequest request
    ) {
        try {
            BaseRadixConvertResult result = baseRadixService.convert(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (BaseRadixException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/batch/convert")
    public ResponseEntity<ApiResponse<BaseRadixBatchResult>> batchConvert(
            @RequestBody BaseRadixBatchRequest request
    ) {
        try {
            BaseRadixBatchResult result = baseRadixService.batchConvert(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (BaseRadixException e) {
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
