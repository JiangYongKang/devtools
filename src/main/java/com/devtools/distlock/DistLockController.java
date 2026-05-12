package com.devtools.distlock;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.devtools.distlock.api.DistLockApiRequest;
import com.devtools.distlock.api.DistLockApiResponse;

@RestController
@RequestMapping("/api/distlock")
public class DistLockController {

    private final DistLockService service;

    @Autowired
    public DistLockController(DistLockService service) {
        this.service = service;
    }

    @PostMapping("/acquire")
    public ResponseEntity<DistLockApiResponse<LockAcquireResult>> acquire(
            @RequestBody DistLockApiRequest request
    ) {
        try {
            if (request == null || request.key() == null) {
                return ResponseEntity.badRequest()
                        .body(DistLockApiResponse.error("NULL_INPUT", "key 不能为空"));
            }

            LockAcquireRequest serviceRequest = new LockAcquireRequest(
                    request.key(),
                    request.ttlSeconds()
            );

            LockAcquireResult result = service.acquire(serviceRequest);

            if (result.acquired()) {
                return ResponseEntity.ok(DistLockApiResponse.success(result));
            } else {
                return ResponseEntity.ok(DistLockApiResponse.success(result));
            }
        } catch (DistLockException e) {
            return ResponseEntity.badRequest()
                    .body(DistLockApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(DistLockApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/release")
    public ResponseEntity<DistLockApiResponse<LockReleaseResult>> release(
            @RequestBody DistLockApiRequest request
    ) {
        try {
            if (request == null || request.key() == null) {
                return ResponseEntity.badRequest()
                        .body(DistLockApiResponse.error("NULL_INPUT", "key 不能为空"));
            }
            if (request.token() == null || request.token().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(DistLockApiResponse.error("EMPTY_TOKEN", "token 不能为空"));
            }

            LockReleaseRequest serviceRequest = new LockReleaseRequest(
                    request.key(),
                    request.token()
            );

            LockReleaseResult result = service.release(serviceRequest);
            return ResponseEntity.ok(DistLockApiResponse.success(result));
        } catch (DistLockException e) {
            return ResponseEntity.badRequest()
                    .body(DistLockApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(DistLockApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/renew")
    public ResponseEntity<DistLockApiResponse<LockRenewResult>> renew(
            @RequestBody DistLockApiRequest request
    ) {
        try {
            if (request == null || request.key() == null) {
                return ResponseEntity.badRequest()
                        .body(DistLockApiResponse.error("NULL_INPUT", "key 不能为空"));
            }
            if (request.token() == null || request.token().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(DistLockApiResponse.error("EMPTY_TOKEN", "token 不能为空"));
            }

            LockRenewRequest serviceRequest = new LockRenewRequest(
                    request.key(),
                    request.token()
            );

            LockRenewResult result = service.renew(serviceRequest);
            return ResponseEntity.ok(DistLockApiResponse.success(result));
        } catch (DistLockException e) {
            return ResponseEntity.badRequest()
                    .body(DistLockApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(DistLockApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
