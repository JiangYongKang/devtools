package com.devtools.rediscache;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rediscache")
public class RedisCacheController {

    private final RedisCacheService redisCacheService;

    @Autowired
    public RedisCacheController(RedisCacheService redisCacheService) {
        this.redisCacheService = redisCacheService;
    }

    @PostMapping("/set")
    public ResponseEntity<ApiResponse<RedisCacheSetResult>> set(@RequestBody RedisCacheSetRequest request) {
        try {
            RedisCacheSetResult result = redisCacheService.set(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RedisCacheException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    @PostMapping("/get")
    public ResponseEntity<ApiResponse<RedisCacheGetResult>> get(@RequestBody RedisCacheGetRequest request) {
        try {
            RedisCacheGetResult result = redisCacheService.get(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RedisCacheException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    @PostMapping("/delete")
    public ResponseEntity<ApiResponse<RedisCacheDeleteResult>> delete(@RequestBody RedisCacheDeleteRequest request) {
        try {
            RedisCacheDeleteResult result = redisCacheService.delete(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RedisCacheException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    @PostMapping("/batch/set")
    public ResponseEntity<ApiResponse<RedisCacheBatchSetResult>> batchSet(@RequestBody RedisCacheBatchSetRequest request) {
        try {
            RedisCacheBatchSetResult result = redisCacheService.batchSet(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RedisCacheException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    @PostMapping("/batch/get")
    public ResponseEntity<ApiResponse<RedisCacheBatchGetResult>> batchGet(@RequestBody RedisCacheBatchGetRequest request) {
        try {
            RedisCacheBatchGetResult result = redisCacheService.batchGet(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RedisCacheException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    @PostMapping("/batch/delete")
    public ResponseEntity<ApiResponse<RedisCacheBatchDeleteResult>> batchDelete(@RequestBody RedisCacheBatchDeleteRequest request) {
        try {
            RedisCacheBatchDeleteResult result = redisCacheService.batchDelete(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RedisCacheException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    @PostMapping("/exists")
    public ResponseEntity<ApiResponse<RedisCacheExistsResult>> exists(@RequestBody RedisCacheExistsRequest request) {
        try {
            RedisCacheExistsResult result = redisCacheService.exists(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (RedisCacheException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            String errorComponent
    ) {

        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null);
        }

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage, String errorComponent) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, errorComponent);
        }
    }
}
