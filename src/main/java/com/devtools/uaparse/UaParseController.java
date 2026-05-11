package com.devtools.uaparse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/uaparse")
public class UaParseController {

    private final UaParseService uaParseService;

    @Autowired
    public UaParseController(UaParseService uaParseService) {
        this.uaParseService = uaParseService;
    }

    /**
     * 解析单个 User-Agent 字符串的 HTTP 端点。
     * 字段回填优先级：与服务层一致，先浏览器再操作系统最后设备。
     * 短路失败：参数校验失败或解析失败时立即返回错误响应。
     * 线程安全：控制器方法本身无状态，依赖的服务层方法线程安全。
     *
     * @param request 包含 User-Agent 的请求体
     * @return 解析结果或错误响应
     */
    @PostMapping("/parse")
    public ResponseEntity<ApiResponse<UaParseResult>> parse(@RequestBody UaParseRequest request) {
        try {
            UaParseResult result = uaParseService.parse(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (UaParseException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 批量解析 User-Agent 的 HTTP 端点。
     * 字段回填优先级：逐项解析，与单个解析一致。
     * 短路失败：由 failFast 参数控制，true 时遇到第一个错误立即停止。
     * 线程安全：控制器方法本身无状态，依赖的服务层方法线程安全。
     * 批量顺序不变量：响应列表顺序与请求列表顺序严格一致。
     *
     * @param request 包含 User-Agent 列表的批量请求体
     * @return 批量解析结果或错误响应
     */
    @PostMapping("/batch/parse")
    public ResponseEntity<ApiResponse<UaBatchParseResult>> batchParse(@RequestBody UaBatchParseRequest request) {
        try {
            UaBatchParseResult result = uaParseService.batchParse(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (UaParseException e) {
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
