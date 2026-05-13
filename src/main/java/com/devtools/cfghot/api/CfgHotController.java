package com.devtools.cfghot.api;

import com.devtools.cfghot.CfgHotException;
import com.devtools.cfghot.CfgHotRegistrationConfig;
import com.devtools.cfghot.CfgHotService;
import com.devtools.cfghot.CfgHotSnapshot;
import com.devtools.cfghot.CfgHotValidator;
import com.devtools.cfghot.parser.JsonContentParser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

@RestController
@RequestMapping("/api/cfghot")
public class CfgHotController {

    private final CfgHotService service;

    @Autowired
    public CfgHotController(CfgHotService service) {
        this.service = service;
    }

    @PostMapping("/register")
    public ResponseEntity<CfgHotApiResponse<CfgHotRegistrationResult>> register(
            @RequestBody CfgHotApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(CfgHotApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.registrationId() == null || request.registrationId().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(CfgHotApiResponse.error("NULL_INPUT", "registrationId is required"));
            }
            if (request.rootPath() == null || request.rootPath().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(CfgHotApiResponse.error("NULL_INPUT", "rootPath is required"));
            }
            if (request.relativeFilePath() == null || request.relativeFilePath().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(CfgHotApiResponse.error("NULL_INPUT", "relativeFilePath is required"));
            }

            Set<String> extensions = new HashSet<>(request.allowedExtensions());

            CfgHotRegistrationConfig config = new CfgHotRegistrationConfig(
                    request.registrationId(),
                    request.rootPath(),
                    request.relativeFilePath(),
                    extensions,
                    request.debounceIntervalMs() != null
                            ? Duration.ofMillis(request.debounceIntervalMs())
                            : CfgHotRegistrationConfig.DEFAULT_DEBOUNCE_INTERVAL,
                    request.maxFileSizeBytes() != null
                            ? request.maxFileSizeBytes()
                            : CfgHotRegistrationConfig.DEFAULT_MAX_FILE_SIZE_BYTES,
                    request.maxQueueDepth() != null
                            ? request.maxQueueDepth()
                            : CfgHotRegistrationConfig.DEFAULT_MAX_QUEUE_DEPTH,
                    request.maxRetries() != null
                            ? request.maxRetries()
                            : CfgHotRegistrationConfig.DEFAULT_MAX_RETRIES,
                    request.retryIntervalMs() != null
                            ? Duration.ofMillis(request.retryIntervalMs())
                            : CfgHotRegistrationConfig.DEFAULT_RETRY_INTERVAL
            );

            String regId = service.register(
                    config,
                    new JsonContentParser(),
                    snapshot -> CfgHotValidator.ValidationResult.ok()
            );

            CfgHotSnapshot snapshot = service.getSnapshot(regId);

            return ResponseEntity.ok(CfgHotApiResponse.success(new CfgHotRegistrationResult(
                    regId,
                    request.rootPath(),
                    request.relativeFilePath(),
                    snapshot != null,
                    Instant.now()
            )));

        } catch (CfgHotException e) {
            return ResponseEntity.badRequest()
                    .body(CfgHotApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(CfgHotApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @GetMapping("/snapshot/{registrationId}")
    public ResponseEntity<CfgHotApiResponse<CfgHotSnapshotView>> getSnapshot(
            @PathVariable String registrationId
    ) {
        try {
            if (registrationId == null || registrationId.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(CfgHotApiResponse.error("NULL_INPUT", "registrationId is required"));
            }

            CfgHotSnapshot snapshot = service.getSnapshot(registrationId);
            if (snapshot == null) {
                return ResponseEntity.ok(CfgHotApiResponse.success(null));
            }

            return ResponseEntity.ok(CfgHotApiResponse.success(CfgHotSnapshotView.fromSnapshot(snapshot)));

        } catch (CfgHotException e) {
            return ResponseEntity.badRequest()
                    .body(CfgHotApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/trigger/{registrationId}")
    public ResponseEntity<CfgHotApiResponse<Boolean>> trigger(
            @PathVariable String registrationId
    ) {
        try {
            if (registrationId == null || registrationId.isBlank()) {
                return ResponseEntity.badRequest()
                        .body(CfgHotApiResponse.error("NULL_INPUT", "registrationId is required"));
            }

            boolean queued = service.triggerFileChange(registrationId);
            return ResponseEntity.ok(CfgHotApiResponse.success(queued));

        } catch (CfgHotException e) {
            return ResponseEntity.badRequest()
                    .body(CfgHotApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @DeleteMapping("/unregister/{registrationId}")
    public ResponseEntity<CfgHotApiResponse<Boolean>> unregister(
            @PathVariable String registrationId
    ) {
        try {
            service.unregister(registrationId);
            return ResponseEntity.ok(CfgHotApiResponse.success(true));
        } catch (CfgHotException e) {
            return ResponseEntity.badRequest()
                    .body(CfgHotApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @GetMapping("/registrations")
    public ResponseEntity<CfgHotApiResponse<java.util.Set<String>>> getRegistrations() {
        return ResponseEntity.ok(CfgHotApiResponse.success(service.getRegistrationIds()));
    }
}
