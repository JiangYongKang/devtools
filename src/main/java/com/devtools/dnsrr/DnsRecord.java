package com.devtools.dnsrr;

public record DnsRecord(
        String owner,
        String normalizedOwner,
        int ttl,
        boolean ttlFromDefault,
        String recordClass,
        DnsRecordType type,
        String rdata,
        String summary,
        boolean txtTruncated,
        int rdataLength
) {
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String owner;
        private String normalizedOwner;
        private int ttl;
        private boolean ttlFromDefault;
        private String recordClass = "IN";
        private DnsRecordType type;
        private String rdata;
        private String summary;
        private boolean txtTruncated;
        private int rdataLength;

        public Builder owner(String owner) {
            this.owner = owner;
            return this;
        }

        public Builder normalizedOwner(String normalizedOwner) {
            this.normalizedOwner = normalizedOwner;
            return this;
        }

        public Builder ttl(int ttl) {
            this.ttl = ttl;
            return this;
        }

        public Builder ttlFromDefault(boolean ttlFromDefault) {
            this.ttlFromDefault = ttlFromDefault;
            return this;
        }

        public Builder recordClass(String recordClass) {
            this.recordClass = recordClass;
            return this;
        }

        public Builder type(DnsRecordType type) {
            this.type = type;
            return this;
        }

        public Builder rdata(String rdata) {
            this.rdata = rdata;
            return this;
        }

        public Builder summary(String summary) {
            this.summary = summary;
            return this;
        }

        public Builder txtTruncated(boolean txtTruncated) {
            this.txtTruncated = txtTruncated;
            return this;
        }

        public Builder rdataLength(int rdataLength) {
            this.rdataLength = rdataLength;
            return this;
        }

        public DnsRecord build() {
            return new DnsRecord(owner, normalizedOwner, ttl, ttlFromDefault, recordClass,
                    type, rdata, summary, txtTruncated, rdataLength);
        }
    }
}
