package com.devtools.tlsfp;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/tls-fingerprint")
public class TlsFingerprintController {
    private final TlsFingerprintService service;

    public TlsFingerprintController(TlsFingerprintService service) {
        this.service = service;
    }

    @PostMapping("/generate")
    public ResponseEntity<FingerprintNormalizer.NormalizedFingerprint> generate(
        @RequestBody ClientHelloFields fields
    ) {
        FingerprintNormalizer.NormalizedFingerprint result = service.generateFingerprint(fields);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/generate/batch")
    public ResponseEntity<List<FingerprintNormalizer.NormalizedFingerprint>> generateBatch(
        @RequestBody List<ClientHelloFields> fieldsList
    ) {
        List<FingerprintNormalizer.NormalizedFingerprint> results = service.generateBatchFingerprints(fieldsList);
        return ResponseEntity.ok(results);
    }

    @PostMapping("/library/import")
    public ResponseEntity<FingerprintLibrary.ImportResult> importFingerprints(
        @RequestBody List<FingerprintLibrary.FingerprintEntry> entries
    ) {
        FingerprintLibrary.ImportResult result = service.importFingerprints(entries);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/match")
    public ResponseEntity<FingerprintMatcher.BatchMatchResult> match(
        @RequestBody List<FingerprintNormalizer.NormalizedFingerprint> fingerprints
    ) {
        FingerprintMatcher.BatchMatchResult result = service.matchFingerprints(fingerprints);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/library/status")
    public ResponseEntity<TlsFingerprintService.LibraryStatus> getLibraryStatus() {
        TlsFingerprintService.LibraryStatus status = service.getLibraryStatus();
        return ResponseEntity.ok(status);
    }

    @DeleteMapping("/library")
    public ResponseEntity<Void> clearLibrary() {
        service.clearLibrary();
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(FingerprintNormalizer.IncompleteHandshakeException.class)
    public ResponseEntity<ErrorResponse> handleIncompleteHandshake(FingerprintNormalizer.IncompleteHandshakeException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(new ErrorResponse("INCOMPLETE_HANDSHAKE", ex.getMessage()));
    }

    @ExceptionHandler(TlsFingerprintService.BatchSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleBatchSizeExceeded(TlsFingerprintService.BatchSizeExceededException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(new ErrorResponse("BATCH_SIZE_EXCEEDED", ex.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(new ErrorResponse("INVALID_ARGUMENT", ex.getMessage()));
    }

    public record ErrorResponse(
        String errorCode,
        String message
    ) {}
}
