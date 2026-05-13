package com.devtools.reqtrace;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/reqtrace")
public class ReqTraceController {

    private final ReqTraceService reqTraceService;

    @Autowired
    public ReqTraceController(ReqTraceService reqTraceService) {
        this.reqTraceService = reqTraceService;
    }

    @PostMapping("/extract")
    public ResponseEntity<ApiResponse<ReqTraceResult>> extract(
            @RequestBody ReqTraceRequest request
    ) {
        try {
            ReqTraceResult result = reqTraceService.extract(request);
            ApiResponse<ReqTraceResult> response = ApiResponse.success(result);
            ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
            if (result.responseHeaders() != null) {
                for (Map.Entry<String, String> header : result.responseHeaders().entrySet()) {
                    builder.header(header.getKey(), header.getValue());
                }
            }
            return builder.body(response);
        } catch (ReqTraceException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/nested")
    public ResponseEntity<ApiResponse<ReqTraceResult>> nested() {
        try {
            ReqTraceResult result = reqTraceService.nestedHandoffTest();
            ApiResponse<ReqTraceResult> response = ApiResponse.success(result);
            ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
            if (result.responseHeaders() != null) {
                for (Map.Entry<String, String> header : result.responseHeaders().entrySet()) {
                    builder.header(header.getKey(), header.getValue());
                }
            }
            return builder.body(response);
        } catch (ReqTraceException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/clear")
    public ResponseEntity<ApiResponse<Void>> clear() {
        reqTraceService.clearContext();
        return ResponseEntity.ok(ApiResponse.success(null));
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
