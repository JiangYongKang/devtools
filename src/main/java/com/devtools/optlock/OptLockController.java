package com.devtools.optlock;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 乐观锁 HTTP 控制器。
 * 线程安全：Spring MVC 默认单例，委托无状态的 OptLockService。
 * 数值与字符串版本比较契约：直接复用 OptLockService 的同源实现，
 *   不手写第二套类型归一化。
 */
@RestController
@RequestMapping("/api/optlock")
public class OptLockController {

    private final OptLockService optLockService;

    @Autowired
    public OptLockController(OptLockService optLockService) {
        this.optLockService = optLockService;
    }

    @PostMapping("/batch-submit")
    public ResponseEntity<OptLockApiResponse<OptLockApiResponse.BatchResultData>> batchSubmit(
            @RequestBody OptLockApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(OptLockApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.items() == null || request.items().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(OptLockApiResponse.error("NULL_INPUT", "items is required"));
            }

            OptLockBatchResult result = optLockService.batchSubmit(request.toServiceRequest());
            return ResponseEntity.ok(OptLockApiResponse.success(
                    OptLockApiResponse.BatchResultData.from(result)));
        } catch (OptLockException e) {
            return ResponseEntity.badRequest()
                    .body(OptLockApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }
}
