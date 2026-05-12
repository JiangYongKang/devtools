package com.devtools.pathjoin;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pathjoin")
public class PathJoinController {

    private final PathJoinService pathJoinService;

    @Autowired
    public PathJoinController(PathJoinService pathJoinService) {
        this.pathJoinService = pathJoinService;
    }

    /**
     * 路径拼接 HTTP 接口。
     * 
     * 绝对片段覆盖顺序：与核心服务一致，由 allowAbsoluteOverride 选项控制；
     * 编码往返边界：与核心服务一致，由 encodingPolicy 选项控制；
     * 最坏情况片段数线性上界：与核心服务一致，maxSegments 控制。
     * 
     * 双斜杠折叠与空片段处理：核心服务统一处理，控制器仅做适配；
     * 线程安全：Spring 控制器单例，依赖注入的服务无状态，并发安全；
     * 是否分配临时缓冲：不额外分配，请求体由框架反序列化。
     * 
     * @param request 拼接请求
     * @return 规范化结果或错误响应
     */
    @PostMapping("/join")
    public ResponseEntity<ApiResponse<PathJoinResult>> join(@RequestBody PathJoinRequest request) {
        try {
            PathJoinResult result = pathJoinService.join(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (PathJoinException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(
                            e.getErrorCode(),
                            e.getMessage(),
                            e.getSnippet(),
                            e.getSegmentIndex()
                    ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage(), "", null));
        }
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            String snippet,
            Integer segmentIndex
    ) {
        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null, null);
        }

        public static <T> ApiResponse<T> error(
                String errorCode,
                String errorMessage,
                String snippet,
                Integer segmentIndex
        ) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, snippet, segmentIndex);
        }
    }
}
