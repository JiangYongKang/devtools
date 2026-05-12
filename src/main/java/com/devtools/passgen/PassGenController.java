package com.devtools.passgen;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/passgen")
public class PassGenController {

    private final PassGenService passGenService;

    @Autowired
    public PassGenController(PassGenService passGenService) {
        this.passGenService = passGenService;
    }

    @PostMapping("/generate")
    public ResponseEntity<ApiResponse<PassGenResult>> generate(
            @RequestBody PassGenRequest request
    ) {
        try {
            PassGenResult result = passGenService.generate(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (PassGenException e) {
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
