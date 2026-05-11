package com.devtools.jsfmt;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/jsfmt")
public class JsToolController {

    private final JsToolService jsToolService;

    @Autowired
    public JsToolController(JsToolService jsToolService) {
        this.jsToolService = jsToolService;
    }

    @PostMapping("/format")
    public ResponseEntity<ApiResponse<JsToolResult>> format(@RequestBody JsFormatRequest request) {
        try {
            JsToolResult result = jsToolService.format(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (JsToolException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getSnippet()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), ""));
        }
    }

    @PostMapping("/compress")
    public ResponseEntity<ApiResponse<JsToolResult>> compress(@RequestBody JsCompressRequest request) {
        try {
            JsToolResult result = jsToolService.compress(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (JsToolException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getSnippet()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), ""));
        }
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            String snippet
    ) {
        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null);
        }

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage, String snippet) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, snippet);
        }
    }
}
