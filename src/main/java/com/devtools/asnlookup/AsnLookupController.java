package com.devtools.asnlookup;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/asn-lookup")
public class AsnLookupController {

    private final AsnLookupService service;

    public AsnLookupController(AsnLookupService service) {
        this.service = service;
    }

    @GetMapping("/asn/{asn}")
    public ResponseEntity<?> getByAsn(@PathVariable long asn) {
        AsnRangeType rangeType = service.validateAsnRange(asn);
        if (rangeType == AsnRangeType.RESERVED && asn != 0) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Invalid ASN range", "asn", asn, "rangeType", rangeType.name()));
        }
        return service.getByAsn(asn)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("error", "Not found", "asn", asn, "registered", false)));
    }

    @GetMapping("/range-type/{rangeType}")
    public ResponseEntity<List<AsnEntry>> getByRangeType(@PathVariable AsnRangeType rangeType) {
        return ResponseEntity.ok(service.getByRangeType(rangeType));
    }

    @GetMapping("/country/{countryCode}")
    public ResponseEntity<List<AsnEntry>> getByCountry(@PathVariable String countryCode) {
        return ResponseEntity.ok(service.getByCountry(countryCode));
    }

    @GetMapping("/search")
    public ResponseEntity<List<AsnEntry>> search(@RequestParam String keyword) {
        return ResponseEntity.ok(service.searchByKeyword(keyword));
    }

    @PostMapping("/batch")
    public ResponseEntity<List<BatchResult>> batchLookup(@RequestBody List<Long> asns) {
        return ResponseEntity.ok(service.batchLookup(asns));
    }

    @PostMapping("/merge")
    public ResponseEntity<MergeResult> merge(@RequestBody List<AsnEntry> entries,
                                             @RequestParam(defaultValue = "true") boolean failOnConflict) {
        MergeResult result = service.mergeAsns(entries, failOnConflict);
        return result.success() ? ResponseEntity.ok(result) : ResponseEntity.status(HttpStatus.CONFLICT).body(result);
    }

    @GetMapping("/export")
    public ResponseEntity<ExportResult> export(@RequestParam(defaultValue = "100") int limit,
                                               @RequestParam(defaultValue = "0") int offset,
                                               @RequestParam(required = false) AsnRangeType rangeType,
                                               @RequestParam(required = false) String country) {
        return ResponseEntity.ok(service.exportAll(limit, offset, rangeType, country));
    }

    @GetMapping("/version")
    public ResponseEntity<Map<String, String>> getVersion() {
        return ResponseEntity.ok(Map.of("version", service.getCurrentVersion()));
    }

    @GetMapping("/validate/{asn}")
    public ResponseEntity<Map<String, Object>> validateAsn(@PathVariable long asn) {
        AsnRangeType rangeType = service.validateAsnRange(asn);
        return ResponseEntity.ok(Map.of(
                "asn", asn,
                "rangeType", rangeType.name(),
                "isValid", rangeType != AsnRangeType.RESERVED || asn == 0,
                "isPrivateUse", rangeType == AsnRangeType.PRIVATE_USE,
                "isDocumentation", rangeType == AsnRangeType.DOCUMENTATION,
                "is16Bit", asn >= AsnLookupService.MIN_16BIT_ASN && asn <= AsnLookupService.MAX_16BIT_ASN,
                "is32Bit", asn >= AsnLookupService.MIN_32BIT_ASN && asn <= AsnLookupService.MAX_32BIT_ASN
        ));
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
