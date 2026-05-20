package com.devtools.httpstatus;

import java.util.Map;
import java.util.Set;

public record StatusEntry(
        int code,
        String reasonPhrase,
        StatusCategory category,
        boolean isIanaRegistered,
        Set<String> aliases,
        Map<String, String> i18nMessages,
        String grpcMappingSuggestion,
        String businessCodeMapping,
        double confidenceLevel,
        String operatorHint,
        long version
) {
    public static Builder builder(int code) {
        return new Builder(code);
    }

    public static class Builder {
        private final int code;
        private String reasonPhrase;
        private StatusCategory category;
        private boolean isIanaRegistered;
        private Set<String> aliases;
        private Map<String, String> i18nMessages;
        private String grpcMappingSuggestion;
        private String businessCodeMapping;
        private double confidenceLevel;
        private String operatorHint;
        private long version;

        private Builder(int code) {
            this.code = code;
            this.confidenceLevel = 1.0;
            this.version = 1;
        }

        public Builder reasonPhrase(String reasonPhrase) {
            this.reasonPhrase = reasonPhrase;
            return this;
        }

        public Builder category(StatusCategory category) {
            this.category = category;
            return this;
        }

        public Builder ianaRegistered(boolean isIanaRegistered) {
            this.isIanaRegistered = isIanaRegistered;
            return this;
        }

        public Builder aliases(Set<String> aliases) {
            this.aliases = aliases;
            return this;
        }

        public Builder i18nMessages(Map<String, String> i18nMessages) {
            this.i18nMessages = i18nMessages;
            return this;
        }

        public Builder grpcMappingSuggestion(String grpcMappingSuggestion) {
            this.grpcMappingSuggestion = grpcMappingSuggestion;
            return this;
        }

        public Builder businessCodeMapping(String businessCodeMapping) {
            this.businessCodeMapping = businessCodeMapping;
            return this;
        }

        public Builder confidenceLevel(double confidenceLevel) {
            this.confidenceLevel = confidenceLevel;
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

        public StatusEntry build() {
            return new StatusEntry(
                    code,
                    reasonPhrase,
                    category,
                    isIanaRegistered,
                    aliases,
                    i18nMessages,
                    grpcMappingSuggestion,
                    businessCodeMapping,
                    confidenceLevel,
                    operatorHint,
                    version
            );
        }
    }
}
