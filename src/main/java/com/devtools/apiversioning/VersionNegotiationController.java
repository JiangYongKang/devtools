package com.devtools.apiversioning;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/versioning")
public class VersionNegotiationController {

    private static final String HEADER_X_API_VERSION = "X-API-Version";
    private static final String HEADER_X_DEPRECATION_WARNING = "X-Deprecation-Warning";
    private static final String HEADER_X_SUNSET_DATE = "X-Sunset-Date";
    private static final String HEADER_X_API_MATRIX_ID = "X-API-Matrix-ID";

    private final VersionNegotiationService service;

    public VersionNegotiationController(VersionNegotiationService service) {
        this.service = service;
    }

    @GetMapping("/negotiate")
    public ResponseEntity<NegotiationResponse> negotiate(
            @RequestHeader(name = HEADER_X_API_VERSION, required = false) String headerVersion,
            @RequestParam(name = "api-version", required = false) String queryVersion
    ) {
        NegotiationResponse response = service.negotiate(headerVersion, queryVersion);

        HttpHeaders headers = new HttpHeaders();
        headers.add(HEADER_X_API_VERSION, response.effectiveVersion());
        headers.add(HEADER_X_API_MATRIX_ID, response.matrixId());

        if (response.deprecation() != null) {
            if (response.deprecation().warningSince() != null) {
                headers.add(HEADER_X_DEPRECATION_WARNING, response.deprecation().warningSince());
            }
            if (response.deprecation().rejectionSince() != null) {
                headers.add(HEADER_X_SUNSET_DATE, response.deprecation().rejectionSince());
            }
        }

        return ResponseEntity.ok().headers(headers).body(response);
    }

    @GetMapping("/matrix")
    public ResponseEntity<NegotiationResponse.CompatibilityMatrix> getMatrix() {
        NegotiationResponse temp = service.negotiate(null, null);
        return ResponseEntity.ok(temp.matrix());
    }

    @ExceptionHandler(ApiVersioningException.class)
    public ResponseEntity<ApiErrorResponse> handleVersioningException(ApiVersioningException ex) {
        HttpStatus status = switch (ex.getErrorCode()) {
            case VERSION_REJECTED -> HttpStatus.GONE;
            case VERSION_NOT_SUPPORTED -> HttpStatus.NOT_FOUND;
            case MUTUALLY_EXCLUSIVE_PARAMS, INVALID_VERSION_FORMAT, INVALID_PREVIEW_CHANNEL -> HttpStatus.BAD_REQUEST;
            case HEADER_TOO_LARGE -> HttpStatus.REQUEST_HEADER_FIELDS_TOO_LARGE;
        };
        return ResponseEntity.status(status).body(ApiErrorResponse.of(ex));
    }
}
