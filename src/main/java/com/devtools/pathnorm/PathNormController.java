package com.devtools.pathnorm;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/pathnorm")
public class PathNormController {

    private final PathNormService pathNormService;

    @Autowired
    public PathNormController(PathNormService pathNormService) {
        this.pathNormService = pathNormService;
    }

    /**
     * 规范化单个路径。
     * 盘符归一：委托给 PathNormService。
     * 双分隔符折叠：委托给 PathNormService。
     * 最坏情况段数线性上界：O(N) 其中 N 为路径字符数。
     * 线程安全：无状态控制器，线程安全。
     * 是否分配归一缓冲：委托给 PathNormService。
     */
    @PostMapping("/normalize")
    public ResponseEntity<ApiResponse<PathNormResult>> normalize(
            @RequestBody PathNormRequest request
    ) {
        try {
            PathNormResult result = pathNormService.normalize(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (PathNormException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage(), e.getComponent()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), null));
        }
    }

    /**
     * API 响应封装类。
     * 盘符归一：不涉及。
     * 双分隔符折叠：不涉及。
     * 最坏情况段数线性上界：O(1)。
     * 线程安全：不可变记录类，线程安全。
     * 是否分配归一缓冲：不分配。
     */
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
