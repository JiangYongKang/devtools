package com.devtools.cspparse;

import java.util.Objects;

public class CspSource {
    private final String originalValue;
    private final String normalizedValue;
    private final SourceType sourceType;
    private final boolean isUnsafeInline;
    private final boolean isUnsafeEval;
    private final boolean isStrictDynamic;
    private final boolean isNonce;
    private final boolean isHash;
    private final String nonceValue;
    private final String hashAlgorithm;
    private final String hashValue;

    public enum SourceType {
        KEYWORD,
        SCHEME,
        HOST,
        NONCE,
        HASH,
        UNKNOWN
    }

    private CspSource(Builder builder) {
        this.originalValue = builder.originalValue;
        this.normalizedValue = builder.normalizedValue;
        this.sourceType = builder.sourceType;
        this.isUnsafeInline = builder.isUnsafeInline;
        this.isUnsafeEval = builder.isUnsafeEval;
        this.isStrictDynamic = builder.isStrictDynamic;
        this.isNonce = builder.isNonce;
        this.isHash = builder.isHash;
        this.nonceValue = builder.nonceValue;
        this.hashAlgorithm = builder.hashAlgorithm;
        this.hashValue = builder.hashValue;
    }

    public static CspSource parse(String source) {
        if (source == null || source.isEmpty()) {
            return new Builder(source, SourceType.UNKNOWN).build();
        }

        String trimmed = source.trim().toLowerCase();
        Builder builder = new Builder(source, SourceType.UNKNOWN);

        if ("'unsafe-inline'".equals(trimmed)) {
            builder.sourceType(SourceType.KEYWORD)
                    .normalizedValue("'unsafe-inline'")
                    .isUnsafeInline(true);
        } else if ("'unsafe-eval'".equals(trimmed)) {
            builder.sourceType(SourceType.KEYWORD)
                    .normalizedValue("'unsafe-eval'")
                    .isUnsafeEval(true);
        } else if ("'strict-dynamic'".equals(trimmed)) {
            builder.sourceType(SourceType.KEYWORD)
                    .normalizedValue("'strict-dynamic'")
                    .isStrictDynamic(true);
        } else if ("'self'".equals(trimmed) || "'none'".equals(trimmed) ||
                "'unsafe-hashes'".equals(trimmed) || "'report-sample'".equals(trimmed)) {
            builder.sourceType(SourceType.KEYWORD)
                    .normalizedValue(trimmed);
        } else if (trimmed.startsWith("'nonce-")) {
            builder.sourceType(SourceType.NONCE)
                    .isNonce(true)
                    .normalizedValue("'nonce-<value>'");
            int endIndex = trimmed.lastIndexOf("'");
            if (endIndex > 7) {
                builder.nonceValue(source.substring(7, endIndex));
            }
        } else if (trimmed.startsWith("'sha256-") || trimmed.startsWith("'sha384-") || trimmed.startsWith("'sha512-")) {
            builder.sourceType(SourceType.HASH)
                    .isHash(true);
            String algo = trimmed.substring(1, 7);
            builder.hashAlgorithm(algo)
                    .normalizedValue("'" + algo + "-<hash>'");
            int endIndex = trimmed.lastIndexOf("'");
            if (endIndex > 8) {
                builder.hashValue(source.substring(8, endIndex));
            }
        } else if (trimmed.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:$")) {
            builder.sourceType(SourceType.SCHEME)
                    .normalizedValue(trimmed);
        } else {
            builder.sourceType(SourceType.HOST)
                    .normalizedValue(trimmed);
        }

        return builder.build();
    }

    public static class Builder {
        private final String originalValue;
        private String normalizedValue;
        private SourceType sourceType;
        private boolean isUnsafeInline;
        private boolean isUnsafeEval;
        private boolean isStrictDynamic;
        private boolean isNonce;
        private boolean isHash;
        private String nonceValue;
        private String hashAlgorithm;
        private String hashValue;

        public Builder(String originalValue, SourceType sourceType) {
            this.originalValue = originalValue;
            this.normalizedValue = originalValue;
            this.sourceType = sourceType;
        }

        public Builder normalizedValue(String normalizedValue) {
            this.normalizedValue = normalizedValue;
            return this;
        }

        public Builder sourceType(SourceType sourceType) {
            this.sourceType = sourceType;
            return this;
        }

        public Builder isUnsafeInline(boolean isUnsafeInline) {
            this.isUnsafeInline = isUnsafeInline;
            return this;
        }

        public Builder isUnsafeEval(boolean isUnsafeEval) {
            this.isUnsafeEval = isUnsafeEval;
            return this;
        }

        public Builder isStrictDynamic(boolean isStrictDynamic) {
            this.isStrictDynamic = isStrictDynamic;
            return this;
        }

        public Builder isNonce(boolean isNonce) {
            this.isNonce = isNonce;
            return this;
        }

        public Builder isHash(boolean isHash) {
            this.isHash = isHash;
            return this;
        }

        public Builder nonceValue(String nonceValue) {
            this.nonceValue = nonceValue;
            return this;
        }

        public Builder hashAlgorithm(String hashAlgorithm) {
            this.hashAlgorithm = hashAlgorithm;
            return this;
        }

        public Builder hashValue(String hashValue) {
            this.hashValue = hashValue;
            return this;
        }

        public CspSource build() {
            return new CspSource(this);
        }
    }

    public String getOriginalValue() {
        return originalValue;
    }

    public String getNormalizedValue() {
        return normalizedValue;
    }

    public SourceType getSourceType() {
        return sourceType;
    }

    public boolean isUnsafeInline() {
        return isUnsafeInline;
    }

    public boolean isUnsafeEval() {
        return isUnsafeEval;
    }

    public boolean isStrictDynamic() {
        return isStrictDynamic;
    }

    public boolean isNonce() {
        return isNonce;
    }

    public boolean isHash() {
        return isHash;
    }

    public String getNonceValue() {
        return nonceValue;
    }

    public String getHashAlgorithm() {
        return hashAlgorithm;
    }

    public String getHashValue() {
        return hashValue;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        CspSource cspSource = (CspSource) o;
        return Objects.equals(normalizedValue, cspSource.normalizedValue);
    }

    @Override
    public int hashCode() {
        return Objects.hash(normalizedValue);
    }
}
