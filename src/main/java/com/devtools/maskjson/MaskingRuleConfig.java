package com.devtools.maskjson;

public record MaskingRuleConfig(
        String keyName,
        String pathPattern,
        ValueShape valueShape,
        MaskingStrategy strategy,
        Integer prefixLength,
        Integer suffixLength,
        String salt,
        String maskPlaceholder,
        Boolean allowConflict,
        Boolean irreversible
) {

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String keyName;
        private String pathPattern;
        private ValueShape valueShape = ValueShape.ANY;
        private MaskingStrategy strategy = MaskingStrategy.KEEP_PREFIX_SUFFIX;
        private Integer prefixLength = 3;
        private Integer suffixLength = 4;
        private String salt;
        private String maskPlaceholder = "****";
        private Boolean allowConflict = false;
        private Boolean irreversible = true;

        public Builder keyName(String keyName) {
            this.keyName = keyName;
            return this;
        }

        public Builder pathPattern(String pathPattern) {
            this.pathPattern = pathPattern;
            return this;
        }

        public Builder valueShape(ValueShape valueShape) {
            this.valueShape = valueShape;
            return this;
        }

        public Builder strategy(MaskingStrategy strategy) {
            this.strategy = strategy;
            return this;
        }

        public Builder prefixLength(Integer prefixLength) {
            this.prefixLength = prefixLength;
            return this;
        }

        public Builder suffixLength(Integer suffixLength) {
            this.suffixLength = suffixLength;
            return this;
        }

        public Builder salt(String salt) {
            this.salt = salt;
            return this;
        }

        public Builder maskPlaceholder(String maskPlaceholder) {
            this.maskPlaceholder = maskPlaceholder;
            return this;
        }

        public Builder allowConflict(Boolean allowConflict) {
            this.allowConflict = allowConflict;
            return this;
        }

        public Builder irreversible(Boolean irreversible) {
            this.irreversible = irreversible;
            return this;
        }

        public MaskingRuleConfig build() {
            return new MaskingRuleConfig(
                    keyName,
                    pathPattern,
                    valueShape,
                    strategy,
                    prefixLength,
                    suffixLength,
                    salt,
                    maskPlaceholder,
                    allowConflict,
                    irreversible
            );
        }
    }
}
