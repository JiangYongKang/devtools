package com.devtools.graphqlfmt;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/graphqlfmt")
public class GraphqlFmtController {

    private final GraphqlFmtService graphqlFmtService;

    @Autowired
    public GraphqlFmtController(GraphqlFmtService graphqlFmtService) {
        this.graphqlFmtService = graphqlFmtService;
    }

    @PostMapping("/format")
    public ResponseEntity<ApiResponse<GraphqlFmtResult>> format(@RequestBody GraphqlFormatRequest request) {
        try {
            GraphqlFmtResult result = graphqlFmtService.format(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (GraphqlFmtException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getSnippet(), e.getLineNumber(), e.getColumnNumber()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), "", null, null));
        }
    }

    @PostMapping("/compress")
    public ResponseEntity<ApiResponse<GraphqlFmtResult>> compress(@RequestBody GraphqlCompressRequest request) {
        try {
            GraphqlFmtResult result = graphqlFmtService.compress(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (GraphqlFmtException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getSnippet(), e.getLineNumber(), e.getColumnNumber()));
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

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage, String snippet, Integer lineNumber, Integer columnNumber) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, snippet, lineNumber, columnNumber);
        }
    }
}
