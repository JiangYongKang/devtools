package com.devtools.cookieparse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/cookie-security")
public class CookieSecurityController {
    private final CookieSecurityService service;

    public CookieSecurityController() {
        this.service = new CookieSecurityService();
    }

    @PostMapping("/analyze")
    public ResponseEntity<CookieSecurityService.BatchCookieAnalysisResult> analyze(
            @RequestBody CookieAnalysisApiRequest request
    ) {
        CookieSecurityService.BatchCookieAnalysisResult result = service.analyzeBatch(
            request.requests(),
            request.policyVersion()
        );
        return ResponseEntity.ok(result);
    }

    @GetMapping("/policy-version")
    public ResponseEntity<PolicyVersionResponse> getPolicyVersion() {
        return ResponseEntity.ok(new PolicyVersionResponse(
            CookieSecurityService.CURRENT_POLICY_VERSION,
            CookieSecurityService.MAX_COOKIES_PER_RESPONSE,
            CookieSecurityService.MAX_ATTRIBUTE_LENGTH,
            CookieSecurityService.MAX_BATCH_SIZE
        ));
    }

    @ExceptionHandler(CookieParseException.class)
    public ResponseEntity<CookieErrorResponse> handleCookieParseException(CookieParseException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case SYNTAX_ERROR, INVALID_EXPIRES_FORMAT, UNKNOWN_ATTRIBUTE -> HttpStatus.BAD_REQUEST;
            case POLICY_VERSION_MISMATCH -> HttpStatus.CONFLICT;
            case BATCH_LIMIT_EXCEEDED, COOKIE_COUNT_EXCEEDED, ATTRIBUTE_LENGTH_EXCEEDED -> HttpStatus.PAYLOAD_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(new CookieErrorResponse(
            false,
            ex.getErrorCode(),
            ex.getDetail(),
            ex.getFailedIndex()
        ));
    }

    public record CookieAnalysisApiRequest(
        List<CookieSecurityService.CookieAnalysisRequest> requests,
        String policyVersion
    ) {}

    public record PolicyVersionResponse(
        String currentVersion,
        int maxCookiesPerResponse,
        int maxAttributeLength,
        int maxBatchSize
    ) {}

    public record CookieErrorResponse(
        boolean success,
        CookieParseErrorCode errorCode,
        String errorMessage,
        int failedIndex
    ) {}
}
