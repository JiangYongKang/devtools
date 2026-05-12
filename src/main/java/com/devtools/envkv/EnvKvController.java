package com.devtools.envkv;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/envkv")
public class EnvKvController {

    private final EnvKvService envKvService;

    @Autowired
    public EnvKvController(EnvKvService envKvService) {
        this.envKvService = envKvService;
    }

    @PostMapping("/parse")
    public ResponseEntity<ApiResponse<EnvKvParseResult>> parse(@RequestBody EnvKvParseRequest request) {
        try {
            EnvKvParseResult result = envKvService.parse(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (EnvKvException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getSnippet(),
                            e.getLineNumber(),
                            e.getColumnNumber()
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
            Integer lineNumber,
            Integer columnNumber
    ) {
        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null, null, null);
        }

        public static <T> ApiResponse<T> error(
                String errorCode,
                String errorMessage,
                String snippet,
                Integer lineNumber,
                Integer columnNumber
        ) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, snippet, lineNumber, columnNumber);
        }
    }
}
