package com.devtools.ignorepat;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ignorepat")
public class IgnorePatController {

    private final IgnorePatService ignorePatService;

    @Autowired
    public IgnorePatController(IgnorePatService ignorePatService) {
        this.ignorePatService = ignorePatService;
    }

    @PostMapping("/explain")
    public ResponseEntity<ApiResponse<IgnorePatExplainResult>> explain(@RequestBody IgnorePatExplainRequest request) {
        try {
            IgnorePatExplainResult result = ignorePatService.explain(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (IgnorePatException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getSnippet(),
                            e.getPatternIndex()
                    ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), "", null));
        }
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            String snippet,
            Integer patternIndex
    ) {
        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null, null);
        }

        public static <T> ApiResponse<T> error(
                String errorCode,
                String errorMessage,
                String snippet,
                Integer patternIndex
        ) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, snippet, patternIndex);
        }
    }
}
