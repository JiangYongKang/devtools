package com.devtools.depcmatrix;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class MatrixEntry {

    private final String componentId;
    private final List<String> verifiedRanges;
    private final List<VersionRange> parsedRanges;
    private final String epoch;
    private final long entryVersion;
    private final String lastModifiedBy;
    private final long lastModifiedAt;
    private final String signature;
    private final String signatureAlgorithm;

    private MatrixEntry(Builder builder) {
        this.componentId = builder.componentId;
        this.verifiedRanges = new ArrayList<>(builder.verifiedRanges);
        this.parsedRanges = new ArrayList<>();
        for (String range : verifiedRanges) {
            this.parsedRanges.add(new VersionRange(range));
        }
        this.epoch = builder.epoch;
        this.entryVersion = builder.entryVersion;
        this.lastModifiedBy = builder.lastModifiedBy;
        this.lastModifiedAt = builder.lastModifiedAt;
        this.signature = builder.signature;
        this.signatureAlgorithm = builder.signatureAlgorithm;
    }

    public boolean isVersionVerified(String versionStr) {
        for (VersionRange range : parsedRanges) {
            if (range.contains(versionStr)) {
                return true;
            }
        }
        return false;
    }

    public boolean rangesOverlap(MatrixEntry other) {
        if (other == null) return false;
        for (VersionRange r1 : this.parsedRanges) {
            for (VersionRange r2 : other.parsedRanges) {
                if (r1.overlaps(r2)) {
                    return true;
                }
            }
        }
        return false;
    }

    public String getComponentId() {
        return componentId;
    }

    public List<String> getVerifiedRanges() {
        return new ArrayList<>(verifiedRanges);
    }

    public List<VersionRange> getParsedRanges() {
        return new ArrayList<>(parsedRanges);
    }

    public String getEpoch() {
        return epoch;
    }

    public long getEntryVersion() {
        return entryVersion;
    }

    public String getLastModifiedBy() {
        return lastModifiedBy;
    }

    public long getLastModifiedAt() {
        return lastModifiedAt;
    }

    public String getSignature() {
        return signature;
    }

    public String getSignatureAlgorithm() {
        return signatureAlgorithm;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        MatrixEntry that = (MatrixEntry) o;
        return entryVersion == that.entryVersion &&
                Objects.equals(componentId, that.componentId) &&
                Objects.equals(verifiedRanges, that.verifiedRanges) &&
                Objects.equals(epoch, that.epoch);
    }

    @Override
    public int hashCode() {
        return Objects.hash(componentId, verifiedRanges, epoch, entryVersion);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String componentId;
        private List<String> verifiedRanges = new ArrayList<>();
        private String epoch;
        private long entryVersion = 1;
        private String lastModifiedBy;
        private long lastModifiedAt;
        private String signature;
        private String signatureAlgorithm;

        public Builder componentId(String componentId) {
            this.componentId = componentId;
            return this;
        }

        public Builder addVerifiedRange(String range) {
            if (range != null && !range.isEmpty()) {
                this.verifiedRanges.add(range);
            }
            return this;
        }

        public Builder verifiedRanges(List<String> ranges) {
            if (ranges != null) {
                this.verifiedRanges = new ArrayList<>(ranges);
            }
            return this;
        }

        public Builder epoch(String epoch) {
            this.epoch = epoch;
            return this;
        }

        public Builder entryVersion(long version) {
            this.entryVersion = version;
            return this;
        }

        public Builder lastModifiedBy(String user) {
            this.lastModifiedBy = user;
            return this;
        }

        public Builder lastModifiedAt(long timestamp) {
            this.lastModifiedAt = timestamp;
            return this;
        }

        public Builder signature(String signature) {
            this.signature = signature;
            return this;
        }

        public Builder signatureAlgorithm(String algorithm) {
            this.signatureAlgorithm = algorithm;
            return this;
        }

        public MatrixEntry build() {
            return new MatrixEntry(this);
        }
    }
}
