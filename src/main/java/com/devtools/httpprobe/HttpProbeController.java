package com.devtools.httpprobe;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/httpprobe")
public class HttpProbeController {

    private final HttpProbeService httpProbeService;

    @Autowired
    public HttpProbeController(HttpProbeService httpProbeService) {
        this.httpProbeService = httpProbeService;
    }

    @PostMapping("/probe")
    public ResponseEntity<ApiResponse<HttpProbeResult>> probe(@RequestBody HttpProbeRequest request) {
        try {
            HttpProbeResult result = httpProbeService.probe(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (HttpProbeException e) {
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
