package com.devtools.schedidem.api;

import com.devtools.schedidem.SchedIdemException;
import com.devtools.schedidem.SchedIdemRequest;
import com.devtools.schedidem.SchedIdemResult;
import com.devtools.schedidem.SchedIdemService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/schedidem")
public class SchedIdemController {

    private final SchedIdemService service;

    @Autowired
    public SchedIdemController(SchedIdemService service) {
        this.service = service;
    }

    /**
     * 评估定时触发的幂等性。
     * 时钟 skew 假设：通过服务层的 ClockProvider 统一获取时间。
     * 互斥租约时长：由请求的 windowSeconds 参数控制。
     * 最坏情况判定次数：与服务层一致。
     * 线程安全：控制器层为 Spring 单例，委托给线程安全的服务层。
     */
    @PostMapping("/evaluate")
    public ResponseEntity<SchedIdemApiResponse<SchedIdemApiResult>> evaluate(
            @RequestBody SchedIdemApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(SchedIdemApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.triggerKey() == null || request.triggerKey().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(SchedIdemApiResponse.error("NULL_INPUT", "triggerKey is required"));
            }
            if (request.scheduleExpression() == null || request.scheduleExpression().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(SchedIdemApiResponse.error("NULL_INPUT", "scheduleExpression is required"));
            }

            SchedIdemRequest serviceRequest = convertRequest(request);
            SchedIdemResult result = service.evaluate(serviceRequest);
            return ResponseEntity.ok(SchedIdemApiResponse.success(SchedIdemApiResult.from(result)));
        } catch (SchedIdemException e) {
            return ResponseEntity.badRequest()
                    .body(SchedIdemApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(SchedIdemApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    private SchedIdemRequest convertRequest(SchedIdemApiRequest apiRequest) {
        return new SchedIdemRequest(
                apiRequest.triggerKey(),
                apiRequest.scheduleExpression(),
                apiRequest.expressionVersion(),
                apiRequest.idemSalt(),
                apiRequest.windowSeconds(),
                apiRequest.missToleranceSeconds(),
                apiRequest.timezoneId(),
                apiRequest.planVersion()
        );
    }
}
