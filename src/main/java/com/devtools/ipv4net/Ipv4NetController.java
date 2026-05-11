package com.devtools.ipv4net;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ipv4net")
public class Ipv4NetController {

    private final Ipv4NetService ipv4NetService;

    @Autowired
    public Ipv4NetController(Ipv4NetService ipv4NetService) {
        this.ipv4NetService = ipv4NetService;
    }

    @PostMapping("/calculate")
    public ResponseEntity<ApiResponse<Ipv4NetResult>> calculate(
            @RequestBody Ipv4NetRequest request
    ) {
        try {
            Ipv4NetResult result = ipv4NetService.calculate(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Ipv4NetException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/batch/calculate")
    public ResponseEntity<ApiResponse<Ipv4NetBatchResult>> batchCalculate(
            @RequestBody Ipv4NetBatchRequest request
    ) {
        try {
            Ipv4NetBatchResult result = ipv4NetService.batchCalculate(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (Ipv4NetException e) {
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
