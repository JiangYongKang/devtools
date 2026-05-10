package com.devtools.controller.timestamp;

import com.fasterxml.jackson.annotation.JsonProperty;

public record TimestampApiRequest(
        @JsonProperty("timestamp") Long timestamp,
        @JsonProperty("dateTimeString") String dateTimeString,
        @JsonProperty("granularity") String granularity,
        @JsonProperty("timezoneId") String timezoneId,
        @JsonProperty("formatPattern") String formatPattern,
        @JsonProperty("failFast") Boolean failFast
) {}
