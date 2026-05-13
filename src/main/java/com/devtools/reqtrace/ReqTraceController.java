package com.devtools.reqtrace;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/reqtrace")
public class ReqTraceController {

    private final ReqTraceService reqTraceService;

    @Autowired
    public ReqTraceController(ReqTraceService reqTraceService) {
        this.reqTraceService = reqTraceService;
    }

    /**
     * POST /api/reqtrace/extract：提取或派生追踪标识，成功时将追踪头写入 HTTP 响应头。
     *
     * <p>线程可见性：每请求一个线程，上下文栈为 ThreadLocal，线程间隔离。
     *
     * <p>子线程继承策略：本接口内不创建子线程；跨线程需业务方使用 TraceHandoff。
     *
     * <p>最坏情况上界：头数量校验 + 优先级提取，与 Service 层一致。
     *
     * @param request 请求体
     * @return 响应体（含响应头注入）
     */
    @PostMapping("/extract")
    public ResponseEntity<ApiResponse<ReqTraceResult>> extract(
            @RequestBody ReqTraceRequest request
    ) {
        try {
            ReqTraceResult result = reqTraceService.extract(request);
            ApiResponse<ReqTraceResult> response = ApiResponse.success(result);
            ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
            if (result.responseHeaders() != null) {
                for (Map.Entry<String, String> header : result.responseHeaders().entrySet()) {
                    builder.header(header.getKey(), header.getValue());
                }
            }
            return builder.body(response);
        } catch (ReqTraceException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * POST /api/reqtrace/nested：验证跨线程池 handoff 契约。
     *
     * <p>线程可见性：在内部线程池执行，TraceHandoff 捕获并传递上下文。
     *
     * <p>子线程继承策略：子线程继承 traceId，独立 spanId。
     *
     * @return 子线程中的追踪结果
     */
    @PostMapping("/nested")
    public ResponseEntity<ApiResponse<ReqTraceResult>> nested() {
        try {
            ReqTraceResult result = reqTraceService.nestedHandoffTest();
            ApiResponse<ReqTraceResult> response = ApiResponse.success(result);
            ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
            if (result.responseHeaders() != null) {
                for (Map.Entry<String, String> header : result.responseHeaders().entrySet()) {
                    builder.header(header.getKey(), header.getValue());
                }
            }
            return builder.body(response);
        } catch (ReqTraceException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    /**
     * POST /api/reqtrace/clear：清空当前线程上下文，用于泄漏检测或手动重置。
     *
     * <p>线程可见性：仅当前请求线程。
     */
    @PostMapping("/clear")
    public ResponseEntity<ApiResponse<Void>> clear() {
        reqTraceService.clearContext();
        return ResponseEntity.ok(ApiResponse.success(null));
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
