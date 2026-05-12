package com.devtools.tiercache;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tiercache")
public class TierCacheController {

    private final TierCacheService tierCacheService;

    @Autowired
    public TierCacheController(TierCacheService tierCacheService) {
        this.tierCacheService = tierCacheService;
    }

    /**
     * 创建或更新命名空间的缓存配置。
     * 层级语义：层级 0 为最热层，层级数字越大访问越慢。
     * 线程安全：命名空间级别的锁保证并发安全。
     */
    @PostMapping("/config")
    public ResponseEntity<TierCacheApiResponse<Void>> createConfig(
            @RequestBody TierCacheApiConfigRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.namespace() == null || request.namespace().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "namespace is required"));
            }
            if (request.capacityPolicy() == null || request.capacityPolicy().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "capacityPolicy is required"));
            }
            if (request.levels() == null || request.levels().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "levels is required"));
            }

            tierCacheService.createNamespace(request.toServiceConfig());
            return ResponseEntity.ok(TierCacheApiResponse.success(null));
        } catch (TierCacheException e) {
            return ResponseEntity.badRequest()
                    .body(TierCacheApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(TierCacheApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 写入键值对。
     * 层级晋升策略：写入最热层（层级 0）。
     * 回写策略：写入前检查容量，必要时 LRU 淘汰。
     */
    @PostMapping("/put")
    public ResponseEntity<TierCacheApiResponse<TierCachePutResult>> put(
            @RequestBody TierCacheApiPutRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.namespace() == null || request.namespace().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "namespace is required"));
            }
            if (request.key() == null || request.key().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "key is required"));
            }
            if (request.value() == null) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "value is required"));
            }

            TierCachePutResult result = tierCacheService.put(request.toServiceRequest());
            return ResponseEntity.ok(TierCacheApiResponse.success(result));
        } catch (TierCacheException e) {
            return ResponseEntity.badRequest()
                    .body(TierCacheApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    /**
     * 读取键值对。
     * 层级晋升策略：下层命中则晋升到上一层级，刷新 TTL。
     * 近似 LRU：访问时更新 LRU 顺序。
     */
    @PostMapping("/get")
    public ResponseEntity<TierCacheApiResponse<TierCacheGetResult>> get(
            @RequestBody TierCacheApiGetRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.namespace() == null || request.namespace().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "namespace is required"));
            }
            if (request.key() == null || request.key().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "key is required"));
            }

            TierCacheGetResult result = tierCacheService.get(request.toServiceRequest());
            return ResponseEntity.ok(TierCacheApiResponse.success(result));
        } catch (TierCacheException e) {
            return ResponseEntity.badRequest()
                    .body(TierCacheApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    /**
     * 获取命名空间统计信息。
     */
    @GetMapping("/stats/{namespace}")
    public ResponseEntity<TierCacheApiResponse<TierCacheStats>> getStats(
            @PathVariable String namespace
    ) {
        try {
            if (namespace == null || namespace.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(TierCacheApiResponse.error("NULL_INPUT", "namespace is required"));
            }

            TierCacheStats stats = tierCacheService.getStats(namespace);
            return ResponseEntity.ok(TierCacheApiResponse.success(stats));
        } catch (TierCacheException e) {
            return ResponseEntity.badRequest()
                    .body(TierCacheApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }
}
