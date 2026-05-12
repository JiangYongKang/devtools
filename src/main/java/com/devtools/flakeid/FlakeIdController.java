package com.devtools.flakeid;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/flakeid")
public class FlakeIdController {

    private final FlakeIdService flakeIdService;

    @Autowired
    public FlakeIdController(FlakeIdService flakeIdService) {
        this.flakeIdService = flakeIdService;
    }

    @PostMapping("/generate")
    public ResponseEntity<ApiResponse<FlakeIdGenerateResult>> generate(
            @RequestBody FlakeIdGenerateRequest request
    ) {
        try {
            FlakeIdGenerateResult result = flakeIdService.generate(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (FlakeIdException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/parse")
    public ResponseEntity<ApiResponse<FlakeIdParseResult>> parse(
            @RequestBody FlakeIdParseRequest request
    ) {
        try {
            FlakeIdParseResult result = flakeIdService.parse(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (FlakeIdException e) {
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
