package com.devtools.regex;

import java.util.regex.Pattern;

public class RegexMatchRequest {

    private final String input;
    private final String pattern;
    private final Pattern compiledPattern;
    private final Integer flags;
    private final MatchMode matchMode;
    private final OverlapStrategy overlapStrategy;
    private final GuardrailConfig guardrailConfig;
    private final Boolean includeLineCol;
    private final Boolean normalizeNewlines;
    private final Integer maxMatches;

    private RegexMatchRequest(Builder builder) {
        this.input = builder.input;
        this.pattern = builder.pattern;
        this.compiledPattern = builder.compiledPattern;
        this.flags = builder.flags;
        this.matchMode = builder.matchMode;
        this.overlapStrategy = builder.overlapStrategy;
        this.guardrailConfig = builder.guardrailConfig;
        this.includeLineCol = builder.includeLineCol;
        this.normalizeNewlines = builder.normalizeNewlines;
        this.maxMatches = builder.maxMatches;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String input() {
        return input;
    }

    public String pattern() {
        return pattern;
    }

    public Pattern compiledPattern() {
        return compiledPattern;
    }

    public Integer flags() {
        return flags;
    }

    public MatchMode matchMode() {
        return matchMode;
    }

    public OverlapStrategy overlapStrategy() {
        return overlapStrategy;
    }

    public GuardrailConfig guardrailConfig() {
        return guardrailConfig;
    }

    public Boolean includeLineCol() {
        return includeLineCol;
    }

    public Boolean normalizeNewlines() {
        return normalizeNewlines;
    }

    public Integer maxMatches() {
        return maxMatches;
    }

    public static class Builder {
        private String input;
        private String pattern;
        private Pattern compiledPattern;
        private Integer flags = 0;
        private MatchMode matchMode = MatchMode.FIND;
        private OverlapStrategy overlapStrategy = OverlapStrategy.NON_OVERLAPPING;
        private GuardrailConfig guardrailConfig = GuardrailConfig.defaultConfig();
        private Boolean includeLineCol = false;
        private Boolean normalizeNewlines = false;
        private Integer maxMatches;

        public Builder input(String input) {
            this.input = input;
            return this;
        }

        public Builder pattern(String pattern) {
            this.pattern = pattern;
            return this;
        }

        public Builder compiledPattern(Pattern compiledPattern) {
            this.compiledPattern = compiledPattern;
            return this;
        }

        public Builder flags(Integer flags) {
            this.flags = flags;
            return this;
        }

        public Builder matchMode(MatchMode matchMode) {
            this.matchMode = matchMode;
            return this;
        }

        public Builder overlapStrategy(OverlapStrategy overlapStrategy) {
            this.overlapStrategy = overlapStrategy;
            return this;
        }

        public Builder guardrailConfig(GuardrailConfig guardrailConfig) {
            this.guardrailConfig = guardrailConfig;
            return this;
        }

        public Builder includeLineCol(Boolean includeLineCol) {
            this.includeLineCol = includeLineCol;
            return this;
        }

        public Builder normalizeNewlines(Boolean normalizeNewlines) {
            this.normalizeNewlines = normalizeNewlines;
            return this;
        }

        public Builder maxMatches(Integer maxMatches) {
            this.maxMatches = maxMatches;
            return this;
        }

        public RegexMatchRequest build() {
            return new RegexMatchRequest(this);
        }
    }
}
