package com.devtools.logextract;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/logextract")
public class LogExtractController {

    private final LogExtractService logExtractService;

    @Autowired
    public LogExtractController(LogExtractService logExtractService) {
        this.logExtractService = logExtractService;
    }

    /**
     * 抽取单条日志行的 HTTP 端点。
     * 格式探测顺序：与服务层一致，JSON -> Log4j -> Logback -> Nginx。
     * 失败回退：时间戳解析失败时保留原始字符串，无法识别格式时返回 NO_MATCH。
     * 线程安全：控制器无状态，依赖服务层的线程安全实现。
     *
     * @param request 包含日志行的请求体
     * @return 抽取结果或错误响应
     */
    @PostMapping("/extract")
    public ResponseEntity<ApiResponse<LogExtractResult>> extract(@RequestBody LogExtractRequest request) {
        try {
            LogExtractResult result = logExtractService.extract(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (LogExtractException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 批量抽取日志行的 HTTP 端点。
     * 格式探测顺序：逐项按服务层 AUTO 探测顺序执行。
     * 部分成功聚合：failFast=false 时继续处理所有行；failFast=true 时首错即停。
     * 线程安全：控制器无状态，批量处理由服务层串行执行。
     *
     * @param request 包含日志行列表的批量请求体
     * @return 批量抽取结果或错误响应
     */
    @PostMapping("/batch/extract")
    public ResponseEntity<ApiResponse<LogExtractBatchResult>> batchExtract(@RequestBody LogExtractBatchRequest request) {
        try {
            LogExtractBatchResult result = logExtractService.batchExtract(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (LogExtractException e) {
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
