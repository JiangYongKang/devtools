package com.devtools.apiversioning;

import java.time.Instant;
import java.util.List;

public record NegotiationResponse(
        String requestedVersion,
        String effectiveVersion,
        String status,
        String statusCode,
        DeprecationInfo deprecation,
        CompatibilityMatrix matrix,
        List<String> warnings,
        String matrixId
) {

    public record DeprecationInfo(
            String warningSince,
            String rejectionSince,
            String migrationGuideUrl,
            String sunsetPolicyUrl
    ) {
        public boolean hasMigrationGuideUrl() {
            return migrationGuideUrl != null && !migrationGuideUrl.isBlank();
        }

        public boolean hasSunsetPolicyUrl() {
            return sunsetPolicyUrl != null && !sunsetPolicyUrl.isBlank();
        }
    }

    public record CompatibilityMatrix(
            String defaultVersion,
            List<String> activeVersions,
            List<String> deprecatedVersions,
            List<String> rejectedVersions
    ) {}

    public static NegotiationResponse success(
            VersionTriple requested,
            VersionTriple effective,
            VersionStatus status,
            DeprecationCalendar calendar,
            VersionMatrixSnapshot snapshot
    ) {
        DeprecationInfo deprecationInfo = null;
        if (calendar != null && (calendar.hasWarningDate() || calendar.hasRejectionDate())) {
            deprecationInfo = new DeprecationInfo(
                    calendar.warningSince() != null ? calendar.warningSince().toString() : null,
                    calendar.rejectionSince() != null ? calendar.rejectionSince().toString() : null,
                    calendar.migrationGuideUrl(),
                    calendar.sunsetPolicyUrl()
            );
        }

        List<String> warnings = status.isWarning() ?
                List.of("Version is deprecated, please migrate to the latest version") : null;

        return new NegotiationResponse(
                requested != null ? requested.toHeaderString() : null,
                effective.toHeaderString(),
                status.name().toLowerCase().replace('_', '-'),
                status.getCode(),
                deprecationInfo,
                buildMatrix(snapshot),
                warnings,
                snapshot.getMatrixId()
        );
    }

    private static CompatibilityMatrix buildMatrix(VersionMatrixSnapshot snapshot) {
        Instant now = Instant.now();
        List<String> activeVersions = snapshot.getAllVersions().entrySet().stream()
                .filter(e -> e.getValue().determineStatus(now) == VersionStatus.ACTIVE)
                .map(e -> e.getKey().toHeaderString())
                .sorted()
                .toList();

        List<String> deprecatedVersions = snapshot.getAllVersions().entrySet().stream()
                .filter(e -> e.getValue().determineStatus(now) == VersionStatus.DEPRECATED_WARNING)
                .map(e -> e.getKey().toHeaderString())
                .sorted()
                .toList();

        List<String> rejectedVersions = snapshot.getAllVersions().entrySet().stream()
                .filter(e -> e.getValue().determineStatus(now) == VersionStatus.DEPRECATED_REJECT)
                .map(e -> e.getKey().toHeaderString())
                .sorted()
                .toList();

        return new CompatibilityMatrix(
                snapshot.getDefaultVersion().toHeaderString(),
                activeVersions,
                deprecatedVersions,
                rejectedVersions
        );
    }
}
