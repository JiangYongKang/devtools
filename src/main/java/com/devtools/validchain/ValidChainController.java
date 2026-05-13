package com.devtools.validchain;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/validchain")
public class ValidChainController {

    private final ValidChainService validChainService;

    @Autowired
    public ValidChainController(ValidChainService validChainService) {
        this.validChainService = validChainService;
    }

    @PostMapping("/validate")
    public ResponseEntity<ValidateApiResponse<ValidationResult>> validate(
            @RequestBody ValidateApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(ValidateApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.snapshotId() == null || request.snapshotId().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ValidateApiResponse.error("SNAPSHOT_REQUIRED", "snapshotId is required"));
            }
            if (request.fieldValues() == null) {
                return ResponseEntity.badRequest()
                        .body(ValidateApiResponse.error("NULL_INPUT", "fieldValues is required"));
            }

            ValidationResult result = validChainService.validate(
                    request.snapshotId(),
                    request.version(),
                    request.fieldValues(),
                    request.locale()
            );

            return ResponseEntity.ok(ValidateApiResponse.success(result));
        } catch (ValidChainException e) {
            return ResponseEntity.badRequest()
                    .body(ValidateApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ValidateApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/validate/batch")
    public ResponseEntity<ValidateApiResponse<List<ValidationResult>>> validateBatch(
            @RequestBody ValidateApiRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(ValidateApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            if (request.snapshotId() == null || request.snapshotId().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ValidateApiResponse.error("SNAPSHOT_REQUIRED", "snapshotId is required"));
            }
            if (request.batchFieldValues() == null || request.batchFieldValues().isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(ValidateApiResponse.error("NULL_INPUT", "batchFieldValues is required and cannot be empty"));
            }

            List<ValidationResult> results = validChainService.validateBatch(
                    request.snapshotId(),
                    request.version(),
                    request.batchFieldValues(),
                    request.locale()
            );

            return ResponseEntity.ok(ValidateApiResponse.success(results));
        } catch (ValidChainException e) {
            return ResponseEntity.badRequest()
                    .body(ValidateApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ValidateApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }
}
