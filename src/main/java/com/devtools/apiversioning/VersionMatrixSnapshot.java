package com.devtools.apiversioning;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

public class VersionMatrixSnapshot {

    private static final int MAX_VERSIONS = 50;
    private static final int MAX_HEADER_COUNT = 10;

    private final Map<VersionTriple, DeprecationCalendar> versionCalendar;
    private final VersionTriple defaultVersion;
    private final Instant snapshotTime;
    private final String matrixId;

    public VersionMatrixSnapshot(
            Map<VersionTriple, DeprecationCalendar> versionCalendar,
            VersionTriple defaultVersion,
            String matrixId
    ) {
        if (versionCalendar == null || versionCalendar.isEmpty()) {
            throw new IllegalArgumentException("Version calendar cannot be empty");
        }
        if (versionCalendar.size() > MAX_VERSIONS) {
            throw new IllegalArgumentException("Version count exceeds maximum");
        }
        if (defaultVersion == null) {
            throw new IllegalArgumentException("Default version cannot be null");
        }
        if (!versionCalendar.containsKey(defaultVersion)) {
            throw new IllegalArgumentException("Default version not in calendar");
        }

        this.versionCalendar = Map.copyOf(versionCalendar);
        this.defaultVersion = defaultVersion;
        this.snapshotTime = Instant.now();
        this.matrixId = matrixId;
    }

    public Optional<VersionTriple> findBestMatch(VersionTriple requested) {
        if (requested == null) {
            return Optional.of(defaultVersion);
        }

        if (versionCalendar.containsKey(requested)) {
            return Optional.of(requested);
        }

        VersionTriple bestCandidate = null;
        for (VersionTriple v : versionCalendar.keySet()) {
            if (v.major() == requested.major() &&
                    (requested.isPreview() ? v.previewChannel() == null || v.previewChannel().equals(requested.previewChannel()) : !v.isPreview())) {
                if (bestCandidate == null || v.minor() > bestCandidate.minor()) {
                    bestCandidate = v;
                }
            }
        }

        return Optional.ofNullable(bestCandidate);
    }

    public Optional<DeprecationCalendar> getCalendarFor(VersionTriple version) {
        return Optional.ofNullable(versionCalendar.get(version));
    }

    public VersionStatus getStatusFor(VersionTriple version, Instant now) {
        return getCalendarFor(version)
                .map(cal -> cal.determineStatus(now))
                .orElse(VersionStatus.DEPRECATED_REJECT);
    }

    public boolean isVersionSupported(VersionTriple version) {
        return versionCalendar.containsKey(version);
    }

    public VersionTriple getDefaultVersion() {
        return defaultVersion;
    }

    public Instant getSnapshotTime() {
        return snapshotTime;
    }

    public String getMatrixId() {
        return matrixId;
    }

    public Map<VersionTriple, DeprecationCalendar> getAllVersions() {
        return versionCalendar;
    }

    public int getVersionCount() {
        return versionCalendar.size();
    }

    public int getMaxHeaderCount() {
        return MAX_HEADER_COUNT;
    }

    public int getMaxVersions() {
        return MAX_VERSIONS;
    }
}
