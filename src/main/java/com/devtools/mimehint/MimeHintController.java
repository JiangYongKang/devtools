package com.devtools.mimehint;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * MIME 类型映射查询 HTTP 控制器。
 * 
 * 契约：
 * - 所有业务逻辑委托给 MimeHintService，不重复维护规则表
 * - 查表逻辑单源，HTTP 层仅做参数转换和响应封装
 * - 歧义消解规则与 Service 层保持一致
 * 
 * 线程安全：无状态，并发安全
 */
@RestController
@RequestMapping("/api/mimehint")
public class MimeHintController {

    private final MimeHintService mimeHintService;

    @Autowired
    public MimeHintController(MimeHintService mimeHintService) {
        this.mimeHintService = mimeHintService;
    }

    /**
     * 按扩展名查询 MIME 类型。
     * 大小写折叠：扩展名先去除前导点再转小写
     * 最坏情况复杂度：O(K)，K 为键数量
     */
    @PostMapping("/extension-to-mime")
    public ResponseEntity<MimeHintApiResponse<MimeHintResult>> queryExtensionToMime(
            @RequestBody MimeHintApiRequest request
    ) {
        try {
            if (request == null || request.keys() == null) {
                return ResponseEntity.badRequest()
                        .body(MimeHintApiResponse.error("NULL_INPUT", "keys is required"));
            }

            MimeHintRequest serviceRequest = new MimeHintRequest(
                    MimeHintRequest.QueryDirection.EXTENSION_TO_MIME,
                    request.keys(),
                    parseAmbiguityStrategy(request.ambiguityStrategy()),
                    request.stripParameters(),
                    request.maxKeyCount(),
                    request.maxKeyLength()
            );

            MimeHintResult result = mimeHintService.query(serviceRequest);
            return ResponseEntity.ok(MimeHintApiResponse.success(result));
        } catch (MimeHintException e) {
            return ResponseEntity.badRequest()
                    .body(MimeHintApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(MimeHintApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 按 MIME 类型查询扩展名。
     * 参数剥离顺序：先按分号截断参数，再转小写规范化
     * 最坏情况复杂度：O(K)，K 为键数量
     */
    @PostMapping("/mime-to-extension")
    public ResponseEntity<MimeHintApiResponse<MimeHintResult>> queryMimeToExtension(
            @RequestBody MimeHintApiRequest request
    ) {
        try {
            if (request == null || request.keys() == null) {
                return ResponseEntity.badRequest()
                        .body(MimeHintApiResponse.error("NULL_INPUT", "keys is required"));
            }

            MimeHintRequest serviceRequest = new MimeHintRequest(
                    MimeHintRequest.QueryDirection.MIME_TO_EXTENSION,
                    request.keys(),
                    parseAmbiguityStrategy(request.ambiguityStrategy()),
                    request.stripParameters(),
                    request.maxKeyCount(),
                    request.maxKeyLength()
            );

            MimeHintResult result = mimeHintService.query(serviceRequest);
            return ResponseEntity.ok(MimeHintApiResponse.success(result));
        } catch (MimeHintException e) {
            return ResponseEntity.badRequest()
                    .body(MimeHintApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(MimeHintApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 通用查询入口。
     * 由 direction 参数决定查询方向
     * 最坏情况复杂度：取决于查询方向，O(K)
     */
    @PostMapping("/query")
    public ResponseEntity<MimeHintApiResponse<MimeHintResult>> query(
            @RequestBody MimeHintApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(MimeHintApiResponse.error("NULL_INPUT", "Request cannot be null"));
            }
            if (request.keys() == null) {
                return ResponseEntity.badRequest()
                        .body(MimeHintApiResponse.error("NULL_INPUT", "keys is required"));
            }

            MimeHintRequest.QueryDirection direction = parseDirection(request.direction());
            if (direction == null) {
                return ResponseEntity.badRequest()
                        .body(MimeHintApiResponse.error("INVALID_DIRECTION", "Invalid direction: " + request.direction()));
            }

            MimeHintRequest serviceRequest = new MimeHintRequest(
                    direction,
                    request.keys(),
                    parseAmbiguityStrategy(request.ambiguityStrategy()),
                    request.stripParameters(),
                    request.maxKeyCount(),
                    request.maxKeyLength()
            );

            MimeHintResult result = mimeHintService.query(serviceRequest);
            return ResponseEntity.ok(MimeHintApiResponse.success(result));
        } catch (MimeHintException e) {
            return ResponseEntity.badRequest()
                    .body(MimeHintApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(MimeHintApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 获取服务元信息：表版本、默认限制。
     * 最坏情况复杂度：O(1)
     */
    @GetMapping("/meta")
    public ResponseEntity<MimeHintApiResponse<MetaInfo>> getMeta() {
        MetaInfo meta = new MetaInfo(
                MimeHintService.getTableVersion(),
                MimeHintService.getDefaultMaxKeyCount(),
                MimeHintService.getDefaultMaxKeyLength()
        );
        return ResponseEntity.ok(MimeHintApiResponse.success(meta));
    }

    /**
     * 解析查询方向枚举。
     * 大小写规范化：不区分大小写
     * 最坏情况复杂度：O(1)
     */
    private MimeHintRequest.QueryDirection parseDirection(String direction) {
        if (direction == null) {
            return null;
        }
        try {
            return MimeHintRequest.QueryDirection.valueOf(direction.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * 解析歧义策略枚举。
     * 大小写规范化：不区分大小写
     * 最坏情况复杂度：O(1)
     */
    private MimeHintRequest.AmbiguityStrategy parseAmbiguityStrategy(String strategy) {
        if (strategy == null) {
            return MimeHintRequest.AmbiguityStrategy.PREFERRED_ONLY;
        }
        try {
            return MimeHintRequest.AmbiguityStrategy.valueOf(strategy.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid ambiguityStrategy: " + strategy);
        }
    }

    public record MetaInfo(
            String tableVersion,
            int maxKeyCount,
            int maxKeyLength
    ) {
    }
}
