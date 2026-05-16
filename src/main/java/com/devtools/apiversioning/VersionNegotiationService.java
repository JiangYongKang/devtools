package com.devtools.apiversioning;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class VersionNegotiationService {

    private static final int MAX_HEADER_VALUE_LENGTH = 1024;
    private static final int MAX_VERSION_HEADERS = 5;

    private final VersionMatrixSnapshot snapshot;

    public VersionNegotiationService() {
        this.snapshot = createDefaultSnapshot();
    }

    private VersionMatrixSnapshot createDefaultSnapshot() {
        Map<VersionTriple, DeprecationCalendar> calendar = new HashMap<>();
        Instant now = Instant.now();

        VersionTriple v1_0 = VersionTriple.of(1, 0);
        VersionTriple v1_1 = VersionTriple.of(1, 1);
        VersionTriple v2_0 = VersionTriple.of(2, 0);
        VersionTriple v2_1 = VersionTriple.of(2, 1);
        VersionTriple v2_2 = VersionTriple.of(2, 2);
        VersionTriple v3_0 = VersionTriple.of(3, 0);
        VersionTriple v3_0_beta = VersionTriple.ofPreview(3, 0, "beta");

        calendar.put(v1_0, DeprecationCalendar.withGuides(
                now.minusSeconds(86400 * 90),
                now.minusSeconds(86400 * 30),
                "https://docs.example.com/migration/v1-to-v2",
                "https://docs.example.com/sunset-policy"
        ));

        calendar.put(v1_1, DeprecationCalendar.withGuides(
                now.minusSeconds(86400 * 60),
                now.plusSeconds(86400 * 30),
                "https://docs.example.com/migration/v1-to-v2",
                "https://docs.example.com/sunset-policy"
        ));

        calendar.put(v2_0, DeprecationCalendar.withGuides(
                now.minusSeconds(86400 * 30),
                now.plusSeconds(86400 * 180),
                "https://docs.example.com/migration/v2-to-v3",
                "https://docs.example.com/sunset-policy"
        ));

        calendar.put(v2_1, DeprecationCalendar.of(null, null));
        calendar.put(v2_2, DeprecationCalendar.of(null, null));
        calendar.put(v3_0, DeprecationCalendar.of(null, null));
        calendar.put(v3_0_beta, DeprecationCalendar.of(null, null));

        return new VersionMatrixSnapshot(calendar, v2_2, "matrix-v1-" + now.toEpochMilli());
    }

    public NegotiationResponse negotiate(String headerVersion, String queryVersion) {
        validateInputHeaders(headerVersion, queryVersion);

        VersionTriple requested = parseRequestedVersion(headerVersion, queryVersion);

        Optional<VersionTriple> effectiveOpt = snapshot.findBestMatch(requested);
        if (effectiveOpt.isEmpty()) {
            throw new ApiVersioningException(
                    ApiVersioningException.ErrorCode.VERSION_NOT_SUPPORTED,
                    "Requested version is not supported",
                    "No compatible version found for: " + (requested != null ? requested.toHeaderString() : "default")
            );
        }

        VersionTriple effective = effectiveOpt.get();
        Instant now = Instant.now();
        VersionStatus status = snapshot.getStatusFor(effective, now);

        if (status.isRejected()) {
            throw new ApiVersioningException(
                    ApiVersioningException.ErrorCode.VERSION_REJECTED,
                    "Version has been permanently disabled",
                    "Version " + effective.toHeaderString() + " reached its sunset date"
            );
        }

        DeprecationCalendar calendar = snapshot.getCalendarFor(effective).orElse(null);
        return NegotiationResponse.success(requested, effective, status, calendar, snapshot);
    }

    private void validateInputHeaders(String headerVersion, String queryVersion) {
        if (headerVersion != null && queryVersion != null) {
            throw new ApiVersioningException(
                    ApiVersioningException.ErrorCode.MUTUALLY_EXCLUSIVE_PARAMS,
                    "Cannot specify both header and query parameter versions",
                    "Use either X-API-Version header or api-version query parameter, not both"
            );
        }

        if (headerVersion != null && headerVersion.length() > MAX_HEADER_VALUE_LENGTH) {
            throw new ApiVersioningException(
                    ApiVersioningException.ErrorCode.HEADER_TOO_LARGE,
                    "Version header value exceeds maximum length",
                    "Max length: " + MAX_HEADER_VALUE_LENGTH + ", actual: " + headerVersion.length()
            );
        }

        if (queryVersion != null && queryVersion.length() > MAX_HEADER_VALUE_LENGTH) {
            throw new ApiVersioningException(
                    ApiVersioningException.ErrorCode.HEADER_TOO_LARGE,
                    "Version query parameter value exceeds maximum length",
                    "Max length: " + MAX_HEADER_VALUE_LENGTH + ", actual: " + queryVersion.length()
            );
        }
    }

    private VersionTriple parseRequestedVersion(String headerVersion, String queryVersion) {
        String versionStr = null;
        if (headerVersion != null && !headerVersion.isBlank()) {
            versionStr = headerVersion.trim();
        } else if (queryVersion != null && !queryVersion.isBlank()) {
            versionStr = queryVersion.trim();
        }

        if (versionStr == null) {
            return null;
        }

        try {
            return VersionTriple.parse(versionStr);
        } catch (IllegalArgumentException e) {
            throw new ApiVersioningException(
                    ApiVersioningException.ErrorCode.INVALID_VERSION_FORMAT,
                    "Invalid version format",
                    e.getMessage()
            );
        }
    }

    public VersionMatrixSnapshot getSnapshot() {
        return snapshot;
    }

    public int getMaxHeaderValueLength() {
        return MAX_HEADER_VALUE_LENGTH;
    }

    public int getMaxVersionHeaders() {
        return MAX_VERSION_HEADERS;
    }
}
