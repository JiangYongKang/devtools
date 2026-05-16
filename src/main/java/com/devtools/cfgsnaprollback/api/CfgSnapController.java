package com.devtools.cfgsnaprollback.api;

import com.devtools.cfgsnaprollback.CfgSnapshot;
import com.devtools.cfgsnaprollback.CfgSnapRollbackException;
import com.devtools.cfgsnaprollback.CfgSnapRollbackService;
import com.devtools.cfgsnaprollback.DiffResult;
import com.devtools.cfgsnaprollback.ValidationResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/cfgsnap")
public class CfgSnapController {

    private final CfgSnapRollbackService service;

    @Autowired
    public CfgSnapController(CfgSnapRollbackService service) {
        this.service = service;
    }

    @GetMapping("/current")
    public ResponseEntity<CfgSnapApiResponse<CfgSnapshot>> getCurrent() {
        try {
            CfgSnapshot current = service.getCurrentSnapshot();
            if (current == null) {
                return ResponseEntity.ok(CfgSnapApiResponse.success(null));
            }
            CfgSnapshot masked = service.exportMasked(current.snapshotId());
            return ResponseEntity.ok(CfgSnapApiResponse.success(masked));
        } catch (CfgSnapRollbackException e) {
            return ResponseEntity.badRequest()
                    .body(CfgSnapApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @GetMapping("/history")
    public ResponseEntity<CfgSnapApiResponse<List<CfgSnapshot>>> getHistory() {
        try {
            List<CfgSnapshot> history = service.getHistory();
            return ResponseEntity.ok(CfgSnapApiResponse.success(history));
        } catch (CfgSnapRollbackException e) {
            return ResponseEntity.badRequest()
                    .body(CfgSnapApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/precommit")
    public ResponseEntity<CfgSnapApiResponse<ValidationResult>> precommit(
            @RequestBody PrecommitRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(CfgSnapApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            ValidationResult result = service.precommit(request.entries(), request.label());
            return ResponseEntity.ok(CfgSnapApiResponse.success(result));
        } catch (CfgSnapRollbackException e) {
            return ResponseEntity.badRequest()
                    .body(CfgSnapApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(CfgSnapApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/commit")
    public ResponseEntity<CfgSnapApiResponse<CfgSnapshot>> commit(
            @RequestBody CommitRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(CfgSnapApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            CfgSnapshot snapshot = service.commit(
                    request.entries(),
                    request.label(),
                    request.expectedCurrentSnapshotId()
            );
            CfgSnapshot masked = service.exportMasked(snapshot.snapshotId());
            return ResponseEntity.ok(CfgSnapApiResponse.success(masked));
        } catch (CfgSnapRollbackException e) {
            return ResponseEntity.badRequest()
                    .body(CfgSnapApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(CfgSnapApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/rollback")
    public ResponseEntity<CfgSnapApiResponse<CfgSnapshot>> rollback() {
        try {
            CfgSnapshot snapshot = service.rollback();
            CfgSnapshot masked = service.exportMasked(snapshot.snapshotId());
            return ResponseEntity.ok(CfgSnapApiResponse.success(masked));
        } catch (CfgSnapRollbackException e) {
            return ResponseEntity.badRequest()
                    .body(CfgSnapApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }

    @PostMapping("/diff")
    public ResponseEntity<CfgSnapApiResponse<DiffResult>> diff(
            @RequestBody DiffRequest request
    ) {
        try {
            if (request == null) {
                return ResponseEntity.badRequest()
                        .body(CfgSnapApiResponse.error("NULL_INPUT", "Request body is required"));
            }
            DiffResult result = service.diff(request.baseSnapshotId(), request.targetSnapshotId());
            return ResponseEntity.ok(CfgSnapApiResponse.success(result));
        } catch (CfgSnapRollbackException e) {
            return ResponseEntity.badRequest()
                    .body(CfgSnapApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(CfgSnapApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/clearHistory")
    public ResponseEntity<CfgSnapApiResponse<Integer>> clearHistory() {
        try {
            int cleared = service.clearHistory();
            return ResponseEntity.ok(CfgSnapApiResponse.success(cleared));
        } catch (CfgSnapRollbackException e) {
            return ResponseEntity.badRequest()
                    .body(CfgSnapApiResponse.error(e.getErrorCode(), e.getMessage()));
        }
    }
}
