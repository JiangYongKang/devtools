package com.devtools.asnlookup;

import java.util.Set;

public record AsnEntry(
        long asn,
        String asn4Text,
        String name,
        String countryCode,
        String region,
        AsnRangeType rangeType,
        boolean isProductionVerified,
        Set<String> aliases,
        Set<UpstreamRelation> upstreamRelations,
        String rirName,
        String registrationDate,
        String lastUpdated,
        String operatorHint,
        long version
) {
    public static Builder builder(long asn) {
        return new Builder(asn);
    }

    public record UpstreamRelation(
            long upstreamAsn,
            UpstreamRelationType relationType,
            String bandwidthClass
    ) {
    }

    public static class Builder {
        private final long asn;
        private String asn4Text;
        private String name;
        private String countryCode;
        private String region;
        private AsnRangeType rangeType;
        private boolean isProductionVerified;
        private Set<String> aliases;
        private Set<UpstreamRelation> upstreamRelations;
        private String rirName;
        private String registrationDate;
        private String lastUpdated;
        private String operatorHint;
        private long version;

        private Builder(long asn) {
            this.asn = asn;
            this.version = 1;
        }

        public Builder asn4Text(String asn4Text) {
            this.asn4Text = asn4Text;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder countryCode(String countryCode) {
            this.countryCode = countryCode;
            return this;
        }

        public Builder region(String region) {
            this.region = region;
            return this;
        }

        public Builder rangeType(AsnRangeType rangeType) {
            this.rangeType = rangeType;
            return this;
        }

        public Builder productionVerified(boolean isProductionVerified) {
            this.isProductionVerified = isProductionVerified;
            return this;
        }

        public Builder aliases(Set<String> aliases) {
            this.aliases = aliases;
            return this;
        }

        public Builder upstreamRelations(Set<UpstreamRelation> upstreamRelations) {
            this.upstreamRelations = upstreamRelations;
            return this;
        }

        public Builder rirName(String rirName) {
            this.rirName = rirName;
            return this;
        }

        public Builder registrationDate(String registrationDate) {
            this.registrationDate = registrationDate;
            return this;
        }

        public Builder lastUpdated(String lastUpdated) {
            this.lastUpdated = lastUpdated;
            return this;
        }

        public Builder operatorHint(String operatorHint) {
            this.operatorHint = operatorHint;
            return this;
        }

        public Builder version(long version) {
            this.version = version;
            return this;
        }

        public AsnEntry build() {
            return new AsnEntry(
                    asn,
                    asn4Text,
                    name,
                    countryCode,
                    region,
                    rangeType,
                    isProductionVerified,
                    aliases,
                    upstreamRelations,
                    rirName,
                    registrationDate,
                    lastUpdated,
                    operatorHint,
                    version
            );
        }
    }
}
