package com.devtools.lorem;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/lorem")
public class LoremController {

    private final LoremService loremService;

    @Autowired
    public LoremController(LoremService loremService) {
        this.loremService = loremService;
    }

    /**
     * 按段落数生成假文。
     * 
     * 字数统计定义：
     * - CHARS_ONLY: 仅统计非空格字符
     * - CHARS_WITH_SPACES: 统计所有字符（含空格和分隔符）
     * 
     * 种子哈希稳定性：
     * - 相同种子和参数下输出完全一致
     * 
     * 最坏生成时间与输出长度阶数：
     * - 时间复杂度：O(n)，其中 n 为输出字符数
     * 
     * 线程安全：
     * - 所有方法无状态，可在多线程环境下并发调用
     * 
     * 构建器复用：
     * - 每次调用创建新的 StringBuilder
     * 
     * @param request 生成请求参数
     * @return HTTP 响应
     */
    @PostMapping("/byParagraphs")
    public ResponseEntity<ApiResponse<LoremResult>> generateByParagraphs(@RequestBody LoremRequest request) {
        try {
            LoremResult result = loremService.generateByParagraphs(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (LoremException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    /**
     * 按总字数生成假文。
     * 
     * 字数统计定义：
     * - CHARS_ONLY: 仅统计非空格字符
     * - CHARS_WITH_SPACES: 统计所有字符（含空格和分隔符）
     * 
     * 种子哈希稳定性：
     * - 相同种子和参数下输出完全一致
     * 
     * 最坏生成时间与输出长度阶数：
     * - 时间复杂度：O(n)，其中 n 为输出字符数
     * 
     * 线程安全：
     * - 所有方法无状态，可在多线程环境下并发调用
     * 
     * 构建器复用：
     * - 每次调用创建新的 StringBuilder
     * 
     * @param request 生成请求参数
     * @return HTTP 响应
     */
    @PostMapping("/byTotalChars")
    public ResponseEntity<ApiResponse<LoremResult>> generateByTotalChars(@RequestBody LoremRequest request) {
        try {
            LoremResult result = loremService.generateByTotalChars(request);
            return ResponseEntity.ok(ApiResponse.success(result));
        } catch (LoremException e) {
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
