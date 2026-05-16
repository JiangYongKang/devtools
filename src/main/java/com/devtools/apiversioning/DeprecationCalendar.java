package com.devtools.apiversioning;

import java.time.Instant;

public record DeprecationCalendar(
        Instant warningSince,
        Instant rejectionSince,
        String migrationGuideUrl,
        String sunsetPolicyUrl
) {

    private static final int MAX_URL_LENGTH = 2048;

    public DeprecationCalendar {
        if (migrationGuideUrl != null && migrationGuideUrl.length() > MAX_URL_LENGTH) {
            throw new IllegalArgumentException("Migration guide URL too long");
        }
        if (sunsetPolicyUrl != null && sunsetPolicyUrl.length() > MAX_URL_LENGTH) {
            throw new IllegalArgumentException("Sunset policy URL too long");
        }
    }

    public static DeprecationCalendar of(Instant warningSince, Instant rejectionSince) {
        return new DeprecationCalendar(warningSince, rejectionSince, null, null);
    }

    public static DeprecationCalendar withGuides(
            Instant warningSince,
            Instant rejectionSince,
            String migrationGuideUrl,
            String sunsetPolicyUrl
    ) {
        return new DeprecationCalendar(warningSince, rejectionSince, migrationGuideUrl, sunsetPolicyUrl);
    }

    public boolean hasWarningDate() {
        return warningSince != null;
    }

    public boolean hasRejectionDate() {
        return rejectionSince != null;
    }

    public boolean hasMigrationGuide() {
        return migrationGuideUrl != null && !migrationGuideUrl.isBlank();
    }

    public boolean hasSunsetPolicy() {
        return sunsetPolicyUrl != null && !sunsetPolicyUrl.isBlank();
    }

    public boolean isWarningActive(Instant now) {
        return warningSince != null && !now.isBefore(warningSince);
    }

    public boolean isRejectionActive(Instant now) {
        return rejectionSince != null && !now.isBefore(rejectionSince);
    }

    public VersionStatus determineStatus(Instant now) {
        if (isRejectionActive(now)) {
            return VersionStatus.DEPRECATED_REJECT;
        }
        if (isWarningActive(now)) {
            return VersionStatus.DEPRECATED_WARNING;
        }
        return VersionStatus.ACTIVE;
    }
}
