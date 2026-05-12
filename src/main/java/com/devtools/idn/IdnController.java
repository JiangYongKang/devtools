package com.devtools.idn;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/idn")
public class IdnController {

    private final IdnService idnService;

    @Autowired
    public IdnController(IdnService idnService) {
        this.idnService = idnService;
    }

    @PostMapping("/convert")
    public ResponseEntity<ApiResponse<IdnConvertResult>> convert(
            @RequestBody IdnConvertRequest request
    ) {
        try {
            IdnConvertResult result = idnService.convert(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (IdnException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    @PostMapping("/batch/convert")
    public ResponseEntity<ApiResponse<IdnBatchConvertResult>> batchConvert(
            @RequestBody IdnBatchConvertRequest request
    ) {
        try {
            IdnBatchConvertResult result = idnService.batchConvert(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (IdnException e) {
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
