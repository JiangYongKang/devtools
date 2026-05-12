package com.devtools.idstyle;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/idstyle")
public class IdStyleController {

    private final IdStyleService idStyleService;

    @Autowired
    public IdStyleController(IdStyleService idStyleService) {
        this.idStyleService = idStyleService;
    }

    @PostMapping("/convert")
    public ResponseEntity<ApiResponse<IdStyleConvertResult>> convert(
            @RequestBody IdStyleConvertRequest request
    ) {
        try {
            IdStyleConvertResult result = idStyleService.convert(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (IdStyleException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/batch/convert")
    public ResponseEntity<ApiResponse<IdStyleBatchResult>> batchConvert(
            @RequestBody IdStyleBatchRequest request
    ) {
        try {
            IdStyleBatchResult result = idStyleService.batchConvert(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (IdStyleException e) {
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
