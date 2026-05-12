package com.devtools.restmock;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/restmock")
public class RestMockController {

    private final RestMockService restMockService;

    @Autowired
    public RestMockController(RestMockService restMockService) {
        this.restMockService = restMockService;
    }

    @PostMapping("/validate")
    public ResponseEntity<ApiResponse<RestMockValidateResult>> validate(
            @RequestBody RestMockValidateRequest request) {
        try {
            RestMockValidateResult result = restMockService.validate(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RestMockException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getSnippet(),
                            e.getRuleIndex(),
                            e.getField()
                    ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), "", null, null));
        }
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            String snippet,
            Integer ruleIndex,
            String field
    ) {
        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null, null, null);
        }

        public static <T> ApiResponse<T> error(
                String errorCode,
                String errorMessage,
                String snippet,
                Integer ruleIndex,
                String field
        ) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, snippet, ruleIndex, field);
        }
    }
}
