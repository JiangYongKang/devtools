package com.devtools.smsratelimit.api;

import com.devtools.smsratelimit.SmsRateLimitException;
import com.devtools.smsratelimit.SmsRateLimitRequest;
import com.devtools.smsratelimit.SmsRateLimitResult;
import com.devtools.smsratelimit.SmsRateLimitService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/smsratelimit")
public class SmsRateLimitController {

    private final SmsRateLimitService service;

    public SmsRateLimitController(SmsRateLimitService service) {
        this.service = service;
    }

    @PostMapping("/evaluate")
    public ResponseEntity<SmsRateLimitApiResponse> evaluate(@RequestBody SmsRateLimitApiRequest apiRequest) {
        try {
            SmsRateLimitRequest request = new SmsRateLimitRequest(
                apiRequest.phoneNumber(),
                apiRequest.deviceFingerprint(),
                apiRequest.tenantId(),
                apiRequest.businessScene(),
                apiRequest.supplierResponse(),
                Boolean.TRUE.equals(apiRequest.isRetryableSupplierError())
            );

            SmsRateLimitResult result = service.evaluate(request);

            SmsRateLimitApiResponse.SmsRateLimitApiData data = new SmsRateLimitApiResponse.SmsRateLimitApiData(
                result.allowed(),
                result.reasonCode(),
                result.windowSnapshotHash(),
                result.coolDownRemainingSeconds(),
                result.ruleVersion(),
                result.hitDimensions(),
                result.shadowMode(),
                result.auditTraceId()
            );

            return ResponseEntity.ok(SmsRateLimitApiResponse.success(data));

        } catch (SmsRateLimitException e) {
            SmsRateLimitApiResponse errorResponse = SmsRateLimitApiResponse.error(
                e.getErrorCode(),
                e.getMessage(),
                e.getReasonCode(),
                e.getWindowSnapshotHash(),
                e.getCoolDownRemainingSeconds(),
                e.getErrorDetail()
            );

            HttpStatus status = switch (e.getErrorCode()) {
                case "INVALID_PHONE_FORMAT", "BLACKLISTED_PHONE" -> HttpStatus.BAD_REQUEST;
                default -> HttpStatus.TOO_MANY_REQUESTS;
            };

            return ResponseEntity.status(status).body(errorResponse);
        }
    }

    @GetMapping("/policy")
    public ResponseEntity<SmsRateLimitPolicyApiResponse> getPolicy() {
        return ResponseEntity.ok(SmsRateLimitPolicyApiResponse.fromPolicy(service.getPolicy()));
    }
}
