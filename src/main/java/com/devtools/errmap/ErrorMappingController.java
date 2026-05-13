package com.devtools.errmap;

import com.devtools.errmap.ErrorMappingService.DiagnosticContext;
import com.devtools.errmap.ErrorMappingService.ErrorMappingResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/errmap")
public class ErrorMappingController {

    private final ErrorMappingService mappingService;
    private final ErrorCodeRegistry registry;

    @Autowired
    public ErrorMappingController(ErrorCodeRegistry registry, ErrorMappingService mappingService) {
        this.registry = registry;
        this.mappingService = mappingService;
    }

    /**
     * 映射内部错误码到对外HTTP响应。
     * 映射确定性：相同内部信号与码表版本下，对外码与HTTP状态确定。
     * 并发读快照可见性：通过AtomicReference获取快照，多线程下可见性一致。
     * 最坏情况码表查找时间上界：O(1) HashMap查找。
     */
    @PostMapping("/map")
    public ResponseEntity<ApiErrorResponse> mapErrorCode(@RequestBody MapRequest request) {
        ErrorMappingResult result = mappingService.mapError(
                request.internalCode,
                request.diagnosticContext
        );
        return buildResponse(result);
    }

    /**
     * 触发模拟异常映射，用于测试。
     * 映射确定性：根据exceptionType构造特定异常，映射结果确定。
     * 并发读快照可见性：快照原子引用读取。
     * 最坏情况码表查找时间上界：O(1)。
     */
    @PostMapping("/simulate")
    public ResponseEntity<ApiErrorResponse> simulateError(@RequestBody SimulateRequest request) {
        Throwable throwable = createTestException(request);
        ErrorMappingResult result = mappingService.mapError(throwable);
        return buildResponse(result);
    }

    /**
     * 加载码表快照，支持版本化演进。
     * 并发写快照可见性：通过AtomicReference CAS替换，新请求立即可见新版本。
     * 最坏情况码表加载时间上界：O(n) 构造不可变Map，n为映射条目数（≤1024）。
     */
    @PostMapping("/load-snapshot")
    public ResponseEntity<ApiSuccessResponse> loadSnapshot(@RequestBody SnapshotRequest request) {
        Map<String, ErrorCodeRegistry.MappingEntry> internalMappings = new java.util.HashMap<>();
        if (request.mappings != null) {
            for (Map.Entry<String, MappingEntryDto> entry : request.mappings.entrySet()) {
                MappingEntryDto dto = entry.getValue();
                internalMappings.put(entry.getKey(), new ErrorCodeRegistry.MappingEntry(
                        dto.externalCode,
                        dto.httpStatus,
                        dto.retryable,
                        dto.idempotent,
                        dto.userMessage,
                        dto.deprecationInfo
                ));
            }
        }
        registry.loadSnapshot(
                request.version,
                internalMappings,
                request.externalToInternal
        );
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Snapshot loaded", Map.of("version", request.version))
        );
    }

    /**
     * 查询当前码表版本信息。
     * 并发读快照可见性：原子引用快照读取。
     * 最坏情况码表查找时间上界：O(1)。
     */
    @GetMapping("/version")
    public ResponseEntity<ApiSuccessResponse> getVersion() {
        String version = mappingService.getCurrentCodeTableVersion();
        return ResponseEntity.ok(
                ApiSuccessResponse.success("Current code table version", Map.of("version", version))
        );
    }

    /**
     * 构建HTTP响应，包含可重试与幂等提示头。
     * 提示头契约：Retryable=true时返回X-Error-Retryable=yes，Idempotent=true时返回X-Error-Idempotent=yes。
     * 弃用警告头：映射标记为弃用时返回X-Error-Deprecated=yes及X-Deprecation-Info。
     */
    private ResponseEntity<ApiErrorResponse> buildResponse(ErrorMappingResult result) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Code-Table-Version", result.codeTableVersion());
        
        if (result.retryable()) {
            headers.set("X-Error-Retryable", "yes");
        }
        if (result.idempotent()) {
            headers.set("X-Error-Idempotent", "yes");
        }
        if (result.isDeprecated()) {
            headers.set("X-Error-Deprecated", "yes");
            if (result.deprecationInfo() != null) {
                headers.set("X-Deprecation-Info", result.deprecationInfo());
            }
        }

        DiagnosticContext diag = result.diagnostic();
        ApiErrorResponse response = new ApiErrorResponse(
                false,
                result.externalCode(),
                result.userMessage(),
                diag != null ? diag.content() : null,
                diag != null ? diag.truncated() : false,
                result.isUnknown(),
                result.isDeprecated(),
                result.codeTableVersion(),
                result.internalCode()
        );

        return new ResponseEntity<>(response, headers, HttpStatus.valueOf(result.httpStatus()));
    }

    private Throwable createTestException(SimulateRequest request) {
        if (request.internalCode != null) {
            return new ErrorMappingService.MappedException(
                    request.internalCode,
                    request.message != null ? request.message : "Simulated error"
            );
        }
        if (request.exceptionType != null) {
            switch (request.exceptionType.toLowerCase()) {
                case "illegalargument":
                    return new IllegalArgumentException(request.message != null ? request.message : "Invalid argument");
                case "nullpointer":
                    return new NullPointerException(request.message);
                case "runtime":
                    return new RuntimeException(request.message != null ? request.message : "Runtime error");
                default:
                    return new RuntimeException("Unknown exception type");
            }
        }
        return new RuntimeException("Default simulated error");
    }

    public record MapRequest(String internalCode, String diagnosticContext) {}

    public record SimulateRequest(String internalCode, String exceptionType, String message) {}

    public record MappingEntryDto(
            String externalCode,
            int httpStatus,
            boolean retryable,
            boolean idempotent,
            String userMessage,
            String deprecationInfo
    ) {}

    public record SnapshotRequest(
            String version,
            Map<String, MappingEntryDto> mappings,
            Map<String, String> externalToInternal
    ) {}

    public record ApiErrorResponse(
            boolean success,
            String errorCode,
            String userMessage,
            String diagnostic,
            boolean diagnosticTruncated,
            boolean isUnknown,
            boolean isDeprecated,
            String codeTableVersion,
            String internalCode
    ) {}

    public record ApiSuccessResponse(boolean success, String message, Object data) {
        public static ApiSuccessResponse success(String message, Object data) {
            return new ApiSuccessResponse(true, message, data);
        }
    }
}
