package com.devtools.shellescape;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Shell 转义服务 HTTP 控制器。
 *
 * <p>暴露 REST API 接口，对外提供 Shell 转义能力。
 * 核心逻辑完全委托给 ShellEscapeService，保持门面层轻薄。
 *
 * <p>API 基础路径：/api/shellescape
 *
 * <p>响应格式统一为：
 * <pre>
 * {
 *   "success": true/false,
 *   "data": {...},
 *   "errorCode": "CODE" 或 null,
 *   "errorMessage": "message" 或 null
 * }
 * </pre>
 *
 * <p>HTTP 状态码策略：
 * <ul>
 *   <li>200 OK：业务成功</li>
 *   <li>400 Bad Request：参数错误或业务规则拒绝</li>
 *   <li>500 Internal Server Error：未预期的服务器错误</li>
 * </ul>
 *
 * <p>线程安全：Controller 无状态，Spring 单例管理下线程安全。
 *
 * @since 1.0
 */
@RestController
@RequestMapping("/api/shellescape")
public class ShellEscapeController {

    private final ShellEscapeService shellEscapeService;

    /**
     * 构造函数注入依赖。
     *
     * <p>依赖注入：Spring 自动注入 ShellEscapeService 实例。
     * 服务是无状态的，可安全共享。
     *
     * @param shellEscapeService 核心服务实例
     */
    @Autowired
    public ShellEscapeController(ShellEscapeService shellEscapeService) {
        this.shellEscapeService = shellEscapeService;
    }

    /**
     * 单值转义接口。
     *
     * <p>路径：POST /api/shellescape/escape
     *
     * <p>前置条件：
     * <ul>
     *   <li>Content-Type: application/json</li>
     *   <li>请求体符合 ShellEscapeRequest 结构</li>
     * </ul>
     *
     * <p>成功响应：200 OK，data 为 ShellEscapeResult
     * <p>失败响应：400 Bad Request，errorCode 描述具体原因
     *
     * @param request 转义请求
     * @return HTTP 响应
     */
    @PostMapping("/escape")
    public ResponseEntity<ApiResponse<ShellEscapeResult>> escape(
            @RequestBody ShellEscapeRequest request
    ) {
        try {
            ShellEscapeResult result = shellEscapeService.escape(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (ShellEscapeException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 批量转义接口。
     *
     * <p>路径：POST /api/shellescape/batch/escape
     *
     * <p>前置条件：
     * <ul>
     *   <li>Content-Type: application/json</li>
     *   <li>请求体符合 ShellEscapeBatchRequest 结构</li>
     *   <li>批次大小不超过 100</li>
     *   <li>总字符数不超过 10000</li>
     * </ul>
     *
     * <p>注意：即使单条失败，整个 HTTP 响应仍为 200 OK。
     * 失败信息体现在 items 数组的每个元素中。
     * 只有批次级别的校验失败（如批次过大）才返回 400。
     *
     * @param request 批量转义请求
     * @return HTTP 响应
     */
    @PostMapping("/batch/escape")
    public ResponseEntity<ApiResponse<ShellEscapeBatchResult>> batchEscape(
            @RequestBody ShellEscapeBatchRequest request
    ) {
        try {
            ShellEscapeBatchResult result = shellEscapeService.batchEscape(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (ShellEscapeException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 统一 API 响应结构。
     *
     * <p>成功时：success=true, data!=null, errorCode=null
     * <p>失败时：success=false, data=null, errorCode!=null
     *
     * <p>设计说明：
     * <ul>
     *   <li>泛型 T 允许不同接口返回不同的数据类型</li>
     *   <li>errorCode 为稳定字符串，便于自动化测试断言</li>
     *   <li>errorMessage 为人类可读信息，用于日志和排查</li>
     * </ul>
     *
     * @param <T> 数据类型
     */
    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage
    ) {

        /**
         * 创建成功响应。
         *
         * <p>success=true, errorCode=null, errorMessage=null
         *
         * @param data 业务数据
         * @param <T> 数据类型
         * @return 成功响应
         */
        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null);
        }

        /**
         * 创建失败响应。
         *
         * <p>success=false, data=null
         *
         * @param errorCode 错误码（稳定标识符）
         * @param errorMessage 错误信息（人类可读）
         * @param <T> 数据类型
         * @return 失败响应
         */
        public static <T> ApiResponse<T> error(String errorCode, String errorMessage) {
            return new ApiResponse<>(false, null, errorCode, errorMessage);
        }
    }
}
