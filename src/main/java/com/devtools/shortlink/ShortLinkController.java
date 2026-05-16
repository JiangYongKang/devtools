package com.devtools.shortlink;

import com.devtools.shortlink.store.InMemoryShortLinkStore;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.Set;

@RestController
@RequestMapping("/api/shortlink")
public class ShortLinkController {

    private final ShortLinkService service;

    public ShortLinkController() {
        this.service = new ShortLinkService(
                new InMemoryShortLinkStore(),
                new UrlSecurityValidator(Set.of()),
                java.time.Clock.systemUTC(),
                ShortLinkConfig.DEFAULT_COLLISION_RETRY_UPPER_BOUND,
                ShortLinkConfig.DEFAULT_TENANT_DAILY_QUOTA
        );
    }

    public ShortLinkController(ShortLinkService service) {
        this.service = service;
    }

    @PostMapping("/create")
    public ResponseEntity<ApiResponse<ApiCreateResult>> create(@RequestBody ApiCreateRequest request) {
        if (request == null) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(ShortLinkService.getErrorCodeNullInput(),
                            "Request body cannot be null"));
        }

        ShortLinkRequest serviceRequest = new ShortLinkRequest(
                request.tenantId(),
                request.targetUrl(),
                request.customSlug(),
                request.minSlugLength(),
                request.alphabet(),
                request.idemKey(),
                request.ttlSeconds(),
                request.fingerprintSalt(),
                request.oneTimeToken()
        );

        try {
            ShortLinkResult result = service.create(serviceRequest);
            ApiCreateResult apiResult = new ApiCreateResult(
                    result.slug(),
                    result.targetUrl(),
                    result.tenantId(),
                    result.createdAt() != null ? result.createdAt().toString() : null,
                    result.expireAt() != null ? result.expireAt().toString() : null,
                    result.fingerprint(),
                    result.oneTimeToken(),
                    result.collisionRetries(),
                    result.policyVersion(),
                    result.alphabetVersion()
            );
            return ResponseEntity.ok(ApiResponse.success(apiResult));
        } catch (ShortLinkException e) {
            return handleException(e);
        }
    }

    @GetMapping("/resolve/{slug}")
    public ResponseEntity<ApiResponse<ApiResolveResult>> resolve(@PathVariable String slug) {
        try {
            ShortLinkEntry entry = service.resolve(slug);
            ApiResolveResult apiResult = new ApiResolveResult(
                    entry.slug(),
                    entry.targetUrl(),
                    entry.tenantId(),
                    entry.createdAt() != null ? entry.createdAt().toString() : null,
                    entry.expireAt() != null && !entry.expireAt().equals(java.time.Instant.ofEpochMilli(Long.MAX_VALUE))
                            ? entry.expireAt().toString() : null,
                    entry.fingerprint(),
                    entry.oneTimeToken()
            );
            return ResponseEntity.ok(ApiResponse.success(apiResult));
        } catch (ShortLinkException e) {
            return handleException(e);
        }
    }

    @GetMapping("/redirect/{slug}")
    public ResponseEntity<Void> redirect(@PathVariable String slug) {
        try {
            ShortLinkEntry entry = service.resolve(slug);
            HttpHeaders headers = new HttpHeaders();
            headers.setLocation(URI.create(entry.targetUrl()));
            return ResponseEntity.status(HttpStatus.FOUND).headers(headers).build();
        } catch (ShortLinkException e) {
            if (ShortLinkService.getErrorCodeSlugNotFound().equals(e.getErrorCode())) {
                return ResponseEntity.notFound().build();
            }
            if (ShortLinkException.class.getName().contains("EXPIRED") ||
                    "SLUG_EXPIRED".equals(e.getErrorCode()) ||
                    "ONE_TIME_CONSUMED".equals(e.getErrorCode())) {
                return ResponseEntity.status(HttpStatus.GONE).build();
            }
            return ResponseEntity.badRequest().build();
        }
    }

    @GetMapping("/policy")
    public ResponseEntity<ApiResponse<ApiPolicyResult>> getPolicy() {
        ApiPolicyResult result = new ApiPolicyResult(
                ShortLinkConfig.POLICY_VERSION,
                ShortLinkConfig.ALPHABET_VERSION,
                ShortLinkConfig.RESERVED_WORDS_VERSION,
                ShortLinkConfig.MAX_SLUG_LENGTH,
                ShortLinkConfig.MIN_SLUG_LENGTH,
                ShortLinkConfig.DEFAULT_COLLISION_RETRY_UPPER_BOUND,
                ShortLinkConfig.STATISTICAL_FAILURE_RATE_UPPER_BOUND,
                ShortLinkConfig.MAX_TARGET_URL_LENGTH,
                ShortLinkConfig.DEFAULT_TENANT_DAILY_QUOTA,
                ShortLinkConfig.getReservedWords(),
                ShortLinkConfig.getBrandConflicts()
        );
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    private <T> ResponseEntity<ApiResponse<T>> handleException(ShortLinkException e) {
        HttpStatus status = HttpStatus.BAD_REQUEST;

        String errorCode = e.getErrorCode();
        if (ShortLinkService.getErrorCodeCollisionExhausted().equals(errorCode)
                || ShortLinkService.getErrorCodeQuotaExhausted().equals(errorCode)) {
            status = HttpStatus.TOO_MANY_REQUESTS;
        } else if (ShortLinkService.getErrorCodeSlugNotFound().equals(errorCode)) {
            status = HttpStatus.NOT_FOUND;
        }

        return ResponseEntity.status(status)
                .body(ApiResponse.error(errorCode, e.getMessage(), e.getErrorDetail(), e.getRetryAttempts()));
    }

    public record ApiCreateRequest(
            String tenantId,
            String targetUrl,
            String customSlug,
            Integer minSlugLength,
            String alphabet,
            String idemKey,
            Long ttlSeconds,
            String fingerprintSalt,
            Boolean oneTimeToken
    ) {
    }

    public record ApiCreateResult(
            String slug,
            String targetUrl,
            String tenantId,
            String createdAt,
            String expireAt,
            String fingerprint,
            Boolean oneTimeToken,
            Integer collisionRetries,
            String policyVersion,
            String alphabetVersion
    ) {
    }

    public record ApiResolveResult(
            String slug,
            String targetUrl,
            String tenantId,
            String createdAt,
            String expireAt,
            String fingerprint,
            Boolean oneTimeToken
    ) {
    }

    public record ApiPolicyResult(
            String policyVersion,
            String alphabetVersion,
            String reservedWordsVersion,
            Integer maxSlugLength,
            Integer minSlugLength,
            Integer collisionRetryUpperBound,
            Double statisticalFailureRateUpperBound,
            Integer maxTargetUrlLength,
            Integer defaultTenantDailyQuota,
            java.util.Set<String> reservedWords,
            java.util.Set<String> brandConflicts
    ) {
    }

    public record ApiResponse<T>(
            boolean success,
            T data,
            String errorCode,
            String errorMessage,
            String errorDetail,
            Integer retryAttempts
    ) {

        public static <T> ApiResponse<T> success(T data) {
            return new ApiResponse<>(true, data, null, null, null, null);
        }

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, null, null);
        }

        public static <T> ApiResponse<T> error(String errorCode, String errorMessage,
                                                String errorDetail, Integer retryAttempts) {
            return new ApiResponse<>(false, null, errorCode, errorMessage, errorDetail, retryAttempts);
        }
    }
}
