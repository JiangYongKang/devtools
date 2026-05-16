package com.devtools.depcmatrix;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/depcmatrix")
public class DepcMatrixController {

    private final DepcMatrixService depcMatrixService;

    @Autowired
    public DepcMatrixController(DepcMatrixService depcMatrixService) {
        this.depcMatrixService = depcMatrixService;
    }

    @PostMapping("/register")
    public ResponseEntity<DepcMatrixApiResponse<RegisterResponse>> register(
            @RequestBody RegisterRequest request
    ) {
        try {
            MatrixEntry entry = depcMatrixService.registerEntry(
                    request.componentId(),
                    request.verifiedRanges(),
                    request.epoch(),
                    request.modifiedBy(),
                    request.expectedVersion() != null ? request.expectedVersion() : 0,
                    request.signature(),
                    request.signatureAlgorithm()
            );

            return ResponseEntity.ok(DepcMatrixApiResponse.success(
                    new RegisterResponse(
                            entry.getComponentId(),
                            entry.getEntryVersion(),
                            entry.getVerifiedRanges().size(),
                            entry.getLastModifiedBy(),
                            entry.getLastModifiedAt()
                    )
            ));
        } catch (DepcMatrixException e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/incompatible")
    public ResponseEntity<DepcMatrixApiResponse<IncompatibleResponse>> addIncompatible(
            @RequestBody IncompatibleRequest request
    ) {
        try {
            depcMatrixService.addIncompatiblePair(
                    request.componentA(),
                    request.rangeA(),
                    request.componentB(),
                    request.rangeB(),
                    request.mitigation(),
                    request.cveReference()
            );

            return ResponseEntity.ok(DepcMatrixApiResponse.success(
                    new IncompatibleResponse(
                            request.componentA(),
                            request.rangeA(),
                            request.componentB(),
                            request.rangeB(),
                            true
                    )
            ));
        } catch (DepcMatrixException e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @GetMapping("/query")
    public ResponseEntity<DepcMatrixApiResponse<QueryApiResponse>> query(
            @RequestParam String componentId,
            @RequestParam String version
    ) {
        try {
            DepcMatrixService.QueryResult result = depcMatrixService.queryCompatibility(componentId, version);

            List<IncompatiblePairResponse> incompatibles = result.getIncompatibilities()
                    .stream()
                    .map(p -> new IncompatiblePairResponse(
                            p.getComponentA(),
                            p.getRangeA(),
                            p.getComponentB(),
                            p.getRangeB(),
                            p.getMitigation(),
                            p.getCveReference()
                    ))
                    .toList();

            return ResponseEntity.ok(DepcMatrixApiResponse.success(
                    new QueryApiResponse(
                            result.getComponentId(),
                            result.getVersion(),
                            result.isComponentFound(),
                            result.getEpoch(),
                            result.getVerifiedRanges(),
                            incompatibles,
                            result.isVersionVerified()
                    )
            ));
        } catch (DepcMatrixException e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/batchQuery")
    public ResponseEntity<DepcMatrixApiResponse<BatchQueryApiResponse>> batchQuery(
            @RequestBody BatchQueryRequest request
    ) {
        try {
            DepcMatrixService.BatchQueryResult result = depcMatrixService.batchQueryCompatibility(
                    request.componentVersions()
            );

            List<QueryApiResponse> queryResponses = result.getResults()
                    .stream()
                    .map(r -> {
                        List<IncompatiblePairResponse> incompatibles = r.getIncompatibilities()
                                .stream()
                                .map(p -> new IncompatiblePairResponse(
                                        p.getComponentA(),
                                        p.getRangeA(),
                                        p.getComponentB(),
                                        p.getRangeB(),
                                        p.getMitigation(),
                                        p.getCveReference()
                                ))
                                .toList();
                        return new QueryApiResponse(
                                r.getComponentId(),
                                r.getVersion(),
                                r.isComponentFound(),
                                r.getEpoch(),
                                r.getVerifiedRanges(),
                                incompatibles,
                                r.isVersionVerified()
                        );
                    })
                    .toList();

            return ResponseEntity.ok(DepcMatrixApiResponse.success(
                    new BatchQueryApiResponse(
                            queryResponses,
                            result.isAllCompatible(),
                            result.getIncompatibilityWarnings()
                    )
            ));
        } catch (DepcMatrixException e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @PostMapping("/merge")
    public ResponseEntity<DepcMatrixApiResponse<MergeApiResponse>> merge(
            @RequestBody MergeRequest request
    ) {
        try {
            DepcMatrixService.MergeResult result = depcMatrixService.mergeEntries(
                    request.componentId(),
                    request.additionalRanges(),
                    request.modifiedBy(),
                    request.expectedVersion()
            );

            return ResponseEntity.ok(DepcMatrixApiResponse.success(
                    new MergeApiResponse(
                            result.getMergedEntry().getComponentId(),
                            result.getMergedEntry().getEntryVersion(),
                            result.getMergedEntry().getVerifiedRanges(),
                            result.getOverlapWarnings()
                    )
            ));
        } catch (DepcMatrixException e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @GetMapping("/export")
    public ResponseEntity<DepcMatrixApiResponse<ExportApiResponse>> export(
            @RequestParam(defaultValue = "1000") int maxRows,
            @RequestParam(defaultValue = "JSON") String format
    ) {
        try {
            DepcMatrixService.ExportResult result = depcMatrixService.exportMatrix(maxRows, format);

            List<ExportRowResponse> rows = result.getRows()
                    .stream()
                    .map(r -> new ExportRowResponse(
                            r.componentId(),
                            r.verifiedRange(),
                            r.epoch(),
                            r.entryVersion(),
                            r.lastModifiedBy(),
                            r.lastModifiedAt()
                    ))
                    .toList();

            return ResponseEntity.ok(DepcMatrixApiResponse.success(
                    new ExportApiResponse(
                            result.getMatrixVersion(),
                            result.getRevision(),
                            rows,
                            result.getIncompatiblePairCount(),
                            result.isTruncated(),
                            result.getSignatureAlgorithm()
                    )
            ));
        } catch (DepcMatrixException e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error(e.getErrorCode(), e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(DepcMatrixApiResponse.error("INVALID_PARAMETER", e.getMessage()));
        }
    }

    @GetMapping("/config")
    public ResponseEntity<DepcMatrixApiResponse<ConfigResponse>> config() {
        return ResponseEntity.ok(DepcMatrixApiResponse.success(
                new ConfigResponse(
                        DepcMatrixService.MATRIX_VERSION,
                        DepcMatrixService.MAX_RANGES_PER_COMPONENT,
                        DepcMatrixService.MAX_INCOMPATIBLE_PAIRS,
                        DepcMatrixService.MAX_EXPORT_ROWS,
                        depcMatrixService.getCurrentMatrixVersion()
                )
        ));
    }

    public record RegisterRequest(
            String componentId,
            List<String> verifiedRanges,
            String epoch,
            String modifiedBy,
            Long expectedVersion,
            String signature,
            String signatureAlgorithm
    ) {}

    public record RegisterResponse(
            String componentId,
            long entryVersion,
            int rangeCount,
            String lastModifiedBy,
            long lastModifiedAt
    ) {}

    public record IncompatibleRequest(
            String componentA,
            String rangeA,
            String componentB,
            String rangeB,
            String mitigation,
            String cveReference
    ) {}

    public record IncompatibleResponse(
            String componentA,
            String rangeA,
            String componentB,
            String rangeB,
            boolean added
    ) {}

    public record IncompatiblePairResponse(
            String componentA,
            String rangeA,
            String componentB,
            String rangeB,
            String mitigation,
            String cveReference
    ) {}

    public record QueryApiResponse(
            String componentId,
            String version,
            boolean componentFound,
            String epoch,
            List<String> verifiedRanges,
            List<IncompatiblePairResponse> incompatibilities,
            boolean versionVerified
    ) {}

    public record BatchQueryRequest(
            Map<String, String> componentVersions
    ) {}

    public record BatchQueryApiResponse(
            List<QueryApiResponse> results,
            boolean allCompatible,
            List<String> incompatibilityWarnings
    ) {}

    public record MergeRequest(
            String componentId,
            List<String> additionalRanges,
            String modifiedBy,
            long expectedVersion
    ) {}

    public record MergeApiResponse(
            String componentId,
            long newVersion,
            List<String> mergedRanges,
            List<String> overlapWarnings
    ) {}

    public record ExportRowResponse(
            String componentId,
            String verifiedRange,
            String epoch,
            long entryVersion,
            String lastModifiedBy,
            long lastModifiedAt
    ) {}

    public record ExportApiResponse(
            int matrixVersion,
            long revision,
            List<ExportRowResponse> rows,
            int incompatiblePairCount,
            boolean truncated,
            String signatureAlgorithm
    ) {}

    public record ConfigResponse(
            int matrixVersion,
            int maxRangesPerComponent,
            int maxIncompatiblePairs,
            int maxExportRows,
            long currentRevision
    ) {}
}
