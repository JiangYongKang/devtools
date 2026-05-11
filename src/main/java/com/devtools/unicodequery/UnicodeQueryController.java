package com.devtools.unicodequery;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Unicode 查询 HTTP 控制器。
 * 
 * 契约：
 * - 所有业务逻辑委托给 UnicodeQueryService，不重复维护规则表
 * - API 请求转换为服务层请求，响应统一封装
 * 
 * 线程安全：无状态，并发安全
 */
@RestController
@RequestMapping("/api/unicode")
public class UnicodeQueryController {

    private final UnicodeQueryService unicodeQueryService;

    @Autowired
    public UnicodeQueryController(UnicodeQueryService unicodeQueryService) {
        this.unicodeQueryService = unicodeQueryService;
    }

    /**
     * 按码点查询。
     * 非法输入短路策略：码点无效直接返回 400
     * 最坏情况复杂度：O(1)
     */
    @PostMapping("/query/codepoint")
    public ResponseEntity<UnicodeApiResponse<UnicodeQueryResult>> queryByCodepoint(
            @RequestBody UnicodeApiRequest request
    ) {
        try {
            if (request == null || request.codepoint() == null) {
                return ResponseEntity.badRequest()
                        .body(UnicodeApiResponse.error("NULL_INPUT", "codepoint is required"));
            }

            UnicodeQueryResult result = unicodeQueryService.queryByCodepoint(request.codepoint());
            return ResponseEntity.ok(UnicodeApiResponse.success(result));
        } catch (UnicodeQueryException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 按 UTF-16 代理对查询。
     * 代理对合并顺序：高代理在前，低代理在后
     * 最坏情况复杂度：O(1)
     */
    @PostMapping("/query/surrogate")
    public ResponseEntity<UnicodeApiResponse<UnicodeQueryResult>> queryBySurrogatePair(
            @RequestBody UnicodeApiRequest request
    ) {
        try {
            if (request == null || request.highSurrogate() == null || request.lowSurrogate() == null) {
                return ResponseEntity.badRequest()
                        .body(UnicodeApiResponse.error("NULL_INPUT", "highSurrogate and lowSurrogate are required"));
            }

            UnicodeQueryResult result = unicodeQueryService.queryBySurrogatePair(
                    request.highSurrogate(),
                    request.lowSurrogate()
            );
            return ResponseEntity.ok(UnicodeApiResponse.success(result));
        } catch (UnicodeQueryException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 按字符查询。
     * 最坏情况复杂度：O(1)
     */
    @PostMapping("/query/character")
    public ResponseEntity<UnicodeApiResponse<UnicodeQueryResult>> queryByCharacter(
            @RequestBody UnicodeApiRequest request
    ) {
        try {
            if (request == null || request.input() == null) {
                return ResponseEntity.badRequest()
                        .body(UnicodeApiResponse.error("NULL_INPUT", "input character is required"));
            }

            UnicodeQueryResult result = unicodeQueryService.queryByCharacter(request.input());
            return ResponseEntity.ok(UnicodeApiResponse.success(result));
        } catch (UnicodeQueryException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 字符串分解。
     * 最坏情况复杂度：O(N)，N 为字符串码点数量
     */
    @PostMapping("/query/decompose")
    public ResponseEntity<UnicodeApiResponse<List<UnicodeQueryResult>>> decomposeString(
            @RequestBody UnicodeApiRequest request
    ) {
        try {
            if (request == null || request.input() == null) {
                return ResponseEntity.badRequest()
                        .body(UnicodeApiResponse.error("NULL_INPUT", "input string is required"));
            }

            List<UnicodeQueryResult> result = unicodeQueryService.decomposeString(request.input());
            return ResponseEntity.ok(UnicodeApiResponse.success(result));
        } catch (UnicodeQueryException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 按名称片段搜索。
     * 大小写规范化规则：默认不区分大小写
     * 最坏情况复杂度：O(N)，N 为索引条目数量
     */
    @PostMapping("/query/search")
    public ResponseEntity<UnicodeApiResponse<List<UnicodeQueryResult>>> searchByName(
            @RequestBody UnicodeApiRequest request
    ) {
        try {
            if (request == null || request.nameFragment() == null) {
                return ResponseEntity.badRequest()
                        .body(UnicodeApiResponse.error("NULL_INPUT", "nameFragment is required"));
            }

            boolean caseSensitive = request.caseSensitive() != null && request.caseSensitive();
            int maxResults = request.maxResults() != null ? request.maxResults() : UnicodeQueryService.getDefaultMaxResults();

            List<UnicodeQueryResult> result = unicodeQueryService.searchByName(
                    request.nameFragment(),
                    caseSensitive,
                    maxResults
            );
            return ResponseEntity.ok(UnicodeApiResponse.success(result));
        } catch (UnicodeQueryException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 通用查询入口。
     * 非法输入短路策略：查询类型无效直接返回 400
     * 最坏情况复杂度：取决于查询类型
     */
    @PostMapping("/query")
    public ResponseEntity<UnicodeApiResponse<Object>> executeQuery(
            @RequestBody UnicodeApiRequest request
    ) {
        try {
            UnicodeQueryRequest serviceRequest = convertToServiceRequest(request);
            Object result = unicodeQueryService.executeQuery(serviceRequest);
            return ResponseEntity.ok(UnicodeApiResponse.success(result));
        } catch (UnicodeQueryException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 批量查询。
     * 乘积守卫：总字符数超过限制直接拒绝
     * 最坏情况复杂度：O(K * N)，K 为批量条数
     */
    @PostMapping("/batch/query")
    public ResponseEntity<UnicodeApiResponse<UnicodeBatchQueryResult>> executeBatchQuery(
            @RequestBody UnicodeBatchApiRequest request
    ) {
        try {
            if (request == null || request.items() == null) {
                return ResponseEntity.badRequest()
                        .body(UnicodeApiResponse.error("NULL_INPUT", "Batch request items are required"));
            }

            List<UnicodeQueryRequest> serviceItems = new java.util.ArrayList<>();
            for (UnicodeApiRequest apiReq : request.items()) {
                serviceItems.add(convertToServiceRequest(apiReq));
            }

            UnicodeBatchQueryRequest batchRequest = new UnicodeBatchQueryRequest(
                    serviceItems,
                    request.failFast()
            );

            UnicodeBatchQueryResult result = unicodeQueryService.executeBatchQuery(batchRequest);
            return ResponseEntity.ok(UnicodeApiResponse.success(result));
        } catch (UnicodeQueryException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error(e.getErrorCode(), e.getMessage(), e.getErrorDetail()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(UnicodeApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 将 API 请求转换为服务层请求。
     * 最坏情况复杂度：O(1)
     */
    private UnicodeQueryRequest convertToServiceRequest(UnicodeApiRequest apiRequest) {
        if (apiRequest == null) {
            throw new UnicodeQueryException("NULL_INPUT", "Request cannot be null", "");
        }

        UnicodeQueryRequest.QueryType queryType = parseQueryType(apiRequest.queryType());
        if (queryType == null) {
            throw new UnicodeQueryException("INVALID_QUERY_TYPE", "Invalid queryType: " + apiRequest.queryType(), "");
        }

        return new UnicodeQueryRequest(
                queryType,
                apiRequest.input(),
                apiRequest.codepoint(),
                apiRequest.highSurrogate(),
                apiRequest.lowSurrogate(),
                apiRequest.nameFragment(),
                apiRequest.caseSensitive(),
                apiRequest.maxResults()
        );
    }

    /**
     * 解析查询类型。
     * 大小写规范化：不区分大小写
     * 最坏情况复杂度：O(1)
     */
    private UnicodeQueryRequest.QueryType parseQueryType(String type) {
        if (type == null) {
            return null;
        }
        try {
            return UnicodeQueryRequest.QueryType.valueOf(type.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
