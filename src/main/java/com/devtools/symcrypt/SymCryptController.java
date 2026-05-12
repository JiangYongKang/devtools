package com.devtools.symcrypt;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/symcrypt")
public class SymCryptController {

    private final SymCryptService symCryptService;

    @Autowired
    public SymCryptController(SymCryptService symCryptService) {
        this.symCryptService = symCryptService;
    }

    @PostMapping("/encrypt")
    public ResponseEntity<ApiResponse<SymCryptResult>> encrypt(
            @RequestBody SymCryptEncryptRequest request
    ) {
        try {
            SymCryptResult result = symCryptService.encrypt(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (SymCryptException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/decrypt")
    public ResponseEntity<ApiResponse<SymCryptResult>> decrypt(
            @RequestBody SymCryptDecryptRequest request
    ) {
        try {
            SymCryptResult result = symCryptService.decrypt(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (SymCryptException e) {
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
