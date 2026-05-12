package com.devtools.jsoncheck;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * JSON 语法校验服务 HTTP 控制器。
 *
 * <p>暴露 REST API 接口，对外提供 JSON 语法校验与错误定位能力。
 * 核心逻辑完全委托给 JsonCheckService，保持门面层轻薄。
 *
 * <p>API 基础路径：/api/jsoncheck
 *
 * <p>响应格式统一为：
 * <pre>
 * {
 *   "success": true/false,
 *   "data": {...} 或 null,
 *   "errorCode": "CODE" 或 null,
 *   "errorMessage": "message" 或 null,
 *   "lineNumber": 行号 或 null,
 *   "columnNumber": 列号 或 null,
 *   "offset": 偏移 或 null,
 *   "offendingSnippet": 片段 或 null
 * }
 * </pre>
 *
 * <p>HTTP 状态码策略：
 * <ul>
 *   <li>200 OK：语法校验成功</li>
 *   <li>400 Bad Request：语法错误或参数校验失败</li>
 *   <li>500 Internal Server Error：未预期的服务器错误</li>
 * </ul>
 *
 * <p>线程安全：Controller 无状态，Spring 单例管理下线程安全。
 *
 * <p>边界守卫（与 DOC 一致）：
 * <ul>
 *   <li>默认最大字符数：512000</li>
 *   <li>默认最大嵌套深度：100</li>
 *   <li>默认错误片段半径：40</li>
 * </ul>
 *
 * <p>Unicode 与 BOM 契约：
 * <ul>
 *   <li>输入按 UTF-8 解码后的 Java String 处理</li>
 *   <li>不自动剥离 BOM（EF BB BF），若输入含 BOM 将被视为意外字符而报错</li>
 *   <li>行号计算：\n 触发行计数，\r\n 按单个行结束处理，\r 单独也触发行计数</li>
 * </ul>
 *
 * @since 1.0
 */
@RestController
@RequestMapping("/api/jsoncheck")
public class JsonCheckController {

    private final JsonCheckService jsonCheckService;

    /**
     * 构造函数注入依赖。
     *
     * <p>依赖注入：Spring 自动注入 JsonCheckService 实例。
     * 服务是无状态的，可安全共享。
     *
     * <p>错误恢复点：不适用。
     * <p>流式扫描：不适用。
     * <p>时间阶数：O(1)
     *
     * @param jsonCheckService 核心服务实例
     */
    @Autowired
    public JsonCheckController(JsonCheckService jsonCheckService) {
        this.jsonCheckService = jsonCheckService;
    }

    /**
     * JSON 语法校验接口。
     *
     * <p>路径：POST /api/jsoncheck/check
     *
     * <p>前置条件：
     * <ul>
     *   <li>Content-Type: application/json</li>
     *   <li>请求体符合 JsonCheckRequest 结构</li>
     *   <li>jsonText 非 null 且非空</li>
     *   <li>字符数不超过 maxLength（默认 512000）</li>
     *   <li>嵌套深度不超过 maxDepth（默认 100）</li>
     * </ul>
     *
     * <p>成功响应：200 OK，data 为 JsonCheckResult
     * <p>失败响应：400 Bad Request，errorCode 描述具体原因
     *
     * <p>注意：半截文档（如未闭合对象/数组）必定返回失败。
     *
     * <p>错误恢复点：请求体异常、校验失败时立即返回错误，不继续处理。
     * <p>流式扫描：单次全量校验，不支持增量输入。
     * <p>最坏情况时间阶数：O(n)，由底层服务决定。
     *
     * @param request 校验请求
     * @return HTTP 响应
     */
    @PostMapping("/check")
    public ResponseEntity<JsonCheckApiResponse<JsonCheckResult>> check(
            @RequestBody JsonCheckRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(JsonCheckApiResponse.error("NULL_INPUT", "Request body is required", null, null, null, null));
            }
            if (request.jsonText() == null) {
                return ResponseEntity.badRequest()
                        .body(JsonCheckApiResponse.error("NULL_INPUT", "jsonText field is required", null, null, null, null));
            }
            if (request.jsonText().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(JsonCheckApiResponse.error("EMPTY_INPUT", "jsonText cannot be empty", 1, 1, 0L, ""));
            }

            JsonCheckResult result = jsonCheckService.check(request);
            return ResponseEntity.ok(JsonCheckApiResponse.success(result));
        } catch (JsonCheckException e) {
            return ResponseEntity.badRequest()
                    .body(JsonCheckApiResponse.error(e));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(JsonCheckApiResponse.error("INVALID_PARAMETER", e.getMessage(), null, null, null, null));
        }
    }
}
