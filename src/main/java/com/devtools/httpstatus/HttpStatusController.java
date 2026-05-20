package com.devtools.httpstatus;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/http-status")
public class HttpStatusController {

    private final HttpStatusService service;

    public HttpStatusController(HttpStatusService service) {
        this.service = service;
    }

    @GetMapping("/code/{code}")
    public ResponseEntity<?> getByCode(@PathVariable int code) {
        return service.getByCode(code)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("error", "Not found", "code", code, "registered", false)));
    }

    @GetMapping("/category/{category}")
    public ResponseEntity<List<StatusEntry>> getByCategory(@PathVariable StatusCategory category) {
        return ResponseEntity.ok(service.getByCategory(category));
    }

    @GetMapping("/search")
    public ResponseEntity<List<StatusEntry>> search(@RequestParam String keyword) {
        return ResponseEntity.ok(service.searchByKeyword(keyword));
    }

    @PostMapping("/batch")
    public ResponseEntity<List<BatchResult>> batchLookup(@RequestBody List<Integer> codes) {
        return ResponseEntity.ok(service.batchLookup(codes));
    }

    @PostMapping("/register")
    public ResponseEntity<MergeResult> register(@RequestBody List<StatusEntry> entries,
                                                @RequestParam(defaultValue = "true") boolean failOnConflict) {
        MergeResult result = service.registerCustomCodes(entries, failOnConflict);
        return result.success() ? ResponseEntity.ok(result) : ResponseEntity.status(HttpStatus.CONFLICT).body(result);
    }

    @GetMapping("/export")
    public ResponseEntity<ExportResult> export(@RequestParam(defaultValue = "100") int limit,
                                               @RequestParam(defaultValue = "0") int offset,
                                               @RequestParam(required = false) StatusCategory category) {
        return ResponseEntity.ok(service.exportAll(limit, offset, category));
    }

    @GetMapping("/version")
    public ResponseEntity<Map<String, String>> getVersion() {
        return ResponseEntity.ok(Map.of("version", service.getCurrentVersion()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest()
                .body(Map.of("error", "Invalid request", "message", ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalState(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(Map.of("error", "Limit exceeded", "message", ex.getMessage()));
    }
}
